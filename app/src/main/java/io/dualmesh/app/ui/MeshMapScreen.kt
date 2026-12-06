package io.dualmesh.app.ui

import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.dualmesh.app.DualMeshManager
import io.dualmesh.app.backend.MultiDeviceBackend
import io.dualmesh.app.model.ConnectionState
import io.dualmesh.app.model.MeshNetwork
import io.dualmesh.app.model.MeshNode
import kotlinx.coroutines.delay
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

private data class NodeActionTarget(val network: MeshNetwork, val deviceId: String, val radioName: String, val nodeId: String? = null)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MeshMapDialog(
    manager: DualMeshManager,
    initialDirectory: Boolean = true,
    embedded: Boolean = false,
    onNavigateMap: ((MeshNode) -> Unit)? = null,
    onNavigateNodes: (() -> Unit)? = null,
    focusNodeKey: String? = null,
    onDismiss: () -> Unit,
) {
    val nodes by manager.nodes.collectAsStateWithLifecycle()
    val mcConnections by manager.meshCore.deviceConnections.collectAsStateWithLifecycle()
    val mtConnections by manager.meshtastic.deviceConnections.collectAsStateWithLifecycle()
    val traces by manager.traceRouteResults.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val preferences = remember(context) { NodeMapPreferences(context) }
    val favoriteStore = remember(context) { NodeFavorites(context) }
    var favorites by remember { mutableStateOf(favoriteStore.load()) }
    var routeNode by remember { mutableStateOf<MeshNode?>(null) }
    var filters by remember { mutableStateOf(preferences.load()) }
    var query by rememberSaveable { mutableStateOf("") }
    var showFilters by rememberSaveable { mutableStateOf(false) }
    var showDirectory by rememberSaveable { mutableStateOf(initialDirectory) }
    val listState = rememberLazyListState()
    var sort by rememberSaveable { mutableStateOf(NodeSort.LAST_HEARD) }
    var sortMenu by remember { mutableStateOf(false) }
    var radioMenu by remember { mutableStateOf(false) }
    var actionTarget by remember { mutableStateOf<NodeActionTarget?>(null) }
    var showNodeDetails by rememberSaveable { mutableStateOf(false) }
    var selectedKey by rememberSaveable { mutableStateOf<String?>(null) }
    var fitRequest by remember { mutableIntStateOf(0) }
    var zoomRequest by remember { mutableStateOf<ZoomRequest?>(null) }
    var focusRequest by remember { mutableIntStateOf(0) }
    var traceError by remember { mutableStateOf<String?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            now = System.currentTimeMillis()
        }
    }
    val visible = remember(nodes, filters, query, now, favorites) { filterMapNodes(nodes, filters, query, now, favorites) }
    val radioIds = remember(mcConnections, mtConnections) { (mcConnections + mtConnections).map { MultiDeviceBackend.targetId(it.profile) }.toSet() }
    val ownSplit = remember(nodes, visible, radioIds) { splitOwnNodes(nodes, visible, radioIds) }
    val sortedNodes = remember(ownSplit, sort, favorites) { sortNodeList(ownSplit.others, sort, favorites) }
    val counts = remember(nodes, ownSplit, now) { nodeListCounts(nodes.filterNot { it.localRadio }, ownSplit.others, now) }
    val positioned = remember(visible, ownSplit) { (ownSplit.own + ownSplit.others).filter { it.hasValidMapPosition() } }
    val selected = nodes.firstOrNull { mapNodeKey(it) == selectedKey }
    val connections = mcConnections + mtConnections
    val radios = remember(nodes, connections) {
        (nodes.map { it.deviceId to it.deviceName.ifBlank { "${it.network.label} radio" } } +
            connections.map { MultiDeviceBackend.targetId(it.profile) to it.profile.name })
            .filter { it.first.isNotBlank() }.distinctBy { it.first }.sortedBy { it.second }
    }
    val roles = remember(nodes) {
        nodes.filter { !it.role.isNullOrBlank() }.distinctBy(::mapRoleKey)
            .sortedWith(compareBy({ it.network.name }, { it.role }))
    }
    fun update(value: NodeMapFilters) {
        filters = value
        preferences.save(value)
    }
    fun toggleFavorite(node: MeshNode) {
        val key = mapNodeKey(node)
        favorites = if (key in favorites) favorites - key else favorites + key
        favoriteStore.save(favorites)
    }
    fun connected(node: MeshNode): Boolean = connections.any {
        it.profile.network == node.network && MultiDeviceBackend.targetId(it.profile) == node.deviceId && it.state == ConnectionState.CONNECTED
    }
    fun traceEnabled(node: MeshNode): Boolean = traceAvailable(node, radioConnected = connected(node))
    @Composable fun RadioActionItems() {
        if (connections.isEmpty()) DropdownMenuItem(text = { Text("Connect a radio first") }, onClick = {}, enabled = false)
        connections.forEach { connection ->
            DropdownMenuItem(text = { Text("${connection.profile.network.label} · ${connection.profile.name}") },
                enabled = connection.state == ConnectionState.CONNECTED,
                onClick = {
                    radioMenu = false
                    actionTarget = NodeActionTarget(connection.profile.network, MultiDeviceBackend.targetId(connection.profile), connection.profile.name)
                })
        }
    }
    @Composable fun NodeDetails(node: MeshNode) {
        NodeDetailContent(
            node = node, favorite = mapNodeKey(node) in favorites, onFavorite = { toggleFavorite(node) },
            traces = traces.filter { it.network == node.network && it.deviceId == node.deviceId && it.targetId == node.id },
            traceEnabled = traceEnabled(node),
            onTrace = { traceError = manager.traceRoute(node.network, node.deviceId, node.id).exceptionOrNull()?.message },
            onMap = {
                showNodeDetails = false
                if (onNavigateMap != null) onNavigateMap(node)
                else { selectedKey = mapNodeKey(node); showDirectory = false }
            },
            onStats = if (node.network == MeshNetwork.MESHTASTIC && connected(node)) ({ actionTarget = NodeActionTarget(node.network, node.deviceId, node.deviceName, node.id) }) else null,
            onRoute = if (node.network == MeshNetwork.MESHCORE && connected(node)) ({ routeNode = node }) else null,
        )
    }

    LaunchedEffect(focusNodeKey) {
        if (focusNodeKey != null) selectedKey = focusNodeKey
    }
    BackHandler(embedded && !showDirectory && selected != null && !showNodeDetails && !showFilters && routeNode == null && actionTarget == null) { selectedKey = null }
    ScreenPresentation(embedded, { if (selected != null) selectedKey = null else onDismiss() }) {
        MaterialTheme(typography = Typography()) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().then(if (embedded) Modifier else Modifier.safeDrawingPadding())) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (showDirectory) "Nodes" else "Mesh map", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
                    ownSplit.own.forEach { own -> NodeChip(own, Modifier.padding(start = 6.dp)) }
                    if (showDirectory) TextButton(onClick = { showFilters = true }) { Text("Filters") }
                    if (!embedded) TextButton(onClick = onDismiss) { Text("Close") }
                }
                if (showDirectory) NodeListSummary(counts, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                if (showDirectory || !embedded) {
                TextField(
                    value = query, onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    placeholder = { Text("Filter nodes, IDs, roles, or channels") },
                    singleLine = true,
                    shape = RoundedCornerShape(50),
                    colors = TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                    ),
                    trailingIcon = {
                        if (query.isNotEmpty()) TextButton(onClick = { query = "" }) { Text("Clear") }
                    },
                )
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = filters.meshCore && filters.meshtastic,
                        onClick = { update(filters.copy(meshCore = true, meshtastic = true)) }, label = { Text("Both") },
                    )
                    FilterChip(selected = filters.onlyFavorites, onClick = { update(filters.copy(onlyFavorites = !filters.onlyFavorites)) }, label = { Text("★ Favorites") })
                    FilterChip(selected = filters.meshCore, onClick = { update(filters.copy(meshCore = !filters.meshCore)) }, label = { Text("MC · MeshCore") })
                    FilterChip(selected = filters.meshtastic, onClick = { update(filters.copy(meshtastic = !filters.meshtastic)) }, label = { Text("MT · Meshtastic") })
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!embedded) {
                        TextButton(onClick = { showDirectory = true; selectedKey = null }, enabled = !showDirectory) { Text("Nodes") }
                        TextButton(onClick = { showDirectory = false; selectedKey = null }, enabled = showDirectory) { Text("Map") }
                    }
                    Spacer(Modifier.weight(1f))
                    if (showDirectory) Box {
                        TextButton(onClick = { sortMenu = true }) { Text("Sort") }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            NodeSort.entries.forEach { value -> DropdownMenuItem(text = { Text(if (sort == value) "✓ ${value.label}" else value.label) }, onClick = { sort = value; sortMenu = false }) }
                        }
                    }
                    Box {
                        TextButton(onClick = { radioMenu = true }) { Text("Radio actions") }
                        if (showDirectory || !embedded) DropdownMenu(expanded = radioMenu, onDismissRequest = { radioMenu = false }) {
                            RadioActionItems()
                        }
                    }
                }
                }
                if (showDirectory) {
                    LazyColumn(Modifier.fillMaxWidth().weight(1f), state = listState) {
                        if (ownSplit.own.isNotEmpty()) {
                            item(key = "own-header") { NodeSectionHeader(if (ownSplit.own.size == 1) "Your radio" else "Your radios") }
                            items(ownSplit.own, key = { "own:" + mapNodeKey(it) }) { node ->
                                NodeCard(node, now, mapNodeKey(node) in favorites, onFavorite = { toggleFavorite(node) }, onClick = { selectedKey = mapNodeKey(node); showNodeDetails = true; traceError = null })
                            }
                            item(key = "mesh-header") { NodeSectionHeader("Mesh nodes") }
                        }
                        items(sortedNodes, key = ::mapNodeKey) { node ->
                            NodeCard(node, now, mapNodeKey(node) in favorites, onFavorite = { toggleFavorite(node) }, onClick = { selectedKey = mapNodeKey(node); showNodeDetails = true; traceError = null })
                        }
                        if (visible.isEmpty()) item {
                            Column(Modifier.padding(24.dp)) {
                                Text("No nodes match these filters.")
                                TextButton(onClick = { query = ""; update(NodeMapFilters()) }) { Text("Reset filters") }
                            }
                        }
                    }
                } else {
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    MeshNodeMap(
                        nodes = positioned, labels = filters.showLabels, darkTiles = filters.darkTiles, cluster = filters.clusterNodes,
                        fitRequest = fitRequest, zoomRequest = zoomRequest, onZoomConsumed = { zoomRequest = null },
                        focusRequest = focusRequest, selected = selected,
                        onSelect = { selectedKey = mapNodeKey(it); traceError = null },
                    )
                    val myRadio = ownSplit.own.firstOrNull { it.hasValidMapPosition() }
                    Column(Modifier.align(Alignment.TopCenter).padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box {
                            MapControlCluster(
                                MapControlActions(
                                    onFilters = { showFilters = true },
                                    onToggleLabels = { update(filters.copy(showLabels = !filters.showLabels)) },
                                    onToggleDark = { update(filters.copy(darkTiles = !filters.darkTiles)) },
                                    onRadioActions = { radioMenu = true },
                                    onFit = { fitRequest++ },
                                    onMyRadio = myRadio?.let { node -> { selectedKey = mapNodeKey(node); focusRequest++; traceError = null } },
                                ),
                                labels = filters.showLabels, darkTiles = filters.darkTiles, hasNodes = positioned.isNotEmpty(),
                            )
                            if (embedded) DropdownMenu(expanded = radioMenu, onDismissRequest = { radioMenu = false }) {
                                RadioActionItems()
                            }
                        }
                        Surface(Modifier.padding(top = 8.dp), shape = RoundedCornerShape(14.dp), color = ModalSurface.copy(alpha = 0.88f)) {
                            Text(
                                "${counts.online} online · ${positioned.size} mapped · ${counts.shown} / ${counts.total} nodes",
                                Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                    MapZoomControls(
                        onZoom = { delta -> zoomRequest = ZoomRequest((zoomRequest?.id ?: 0) + 1, delta) },
                        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 36.dp),
                    )
                    if (!embedded) FilledTonalButton(
                        onClick = { showDirectory = true },
                        modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 36.dp),
                    ) { Text("Nodes (${counts.shown})") }
                    if (positioned.isEmpty()) {
                        Surface(
                            modifier = Modifier.align(Alignment.Center).padding(32.dp),
                            shape = RoundedCornerShape(20.dp), tonalElevation = 4.dp,
                        ) {
                            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(if (visible.isEmpty()) "No nodes match these filters" else "No positions for these nodes")
                                TextButton(onClick = { query = ""; update(NodeMapFilters()) }) { Text("Reset filters") }
                            }
                        }
                    }
                }
                }
                if (selected != null && !showDirectory) {
                    Column(Modifier.fillMaxWidth().heightIn(max = 240.dp).verticalScroll(rememberScrollState()).padding(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Selected node", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                            TextButton(onClick = { selectedKey = null }) { Text("Dismiss") }
                        }
                        CompactNodeRow(selected, mapNodeKey(selected) in favorites, onFavorite = { toggleFavorite(selected) }) { showNodeDetails = true }
                        TextButton(onClick = { showNodeDetails = true }) { Text("Node details") }
                    }
                }
            }
        }
        if (showFilters) NodeFilterSheet(
            filters = filters, query = query, radios = radios, roles = roles,
            onUpdate = ::update, onClearQuery = { query = "" }, onDismiss = { showFilters = false },
        )
        if (selected != null && showNodeDetails) {
            Dialog(onDismissRequest = { showNodeDetails = false; if (showDirectory) selectedKey = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp)) {
                        Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { showNodeDetails = false; if (showDirectory) selectedKey = null }) { Text("‹ Back") }
                            Text("Node details", style = MaterialTheme.typography.titleLarge)
                        }
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                            NodeDetails(selected)
                            traceError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
        }
        routeNode?.let { node ->
            val access = manager.meshCore.contactRoutesFor(node.deviceId)
            if (access != null) ContactRouteDialog(node, nodes, access, onDismiss = { routeNode = null })
            else AlertDialog(onDismissRequest = { routeNode = null }, text = { Text("The source radio is no longer connected") }, confirmButton = { TextButton(onClick = { routeNode = null }) { Text("Done") } })
        }
        actionTarget?.let { target ->
            val backend = if (target.network == MeshNetwork.MESHCORE) manager.meshCore else manager.meshtastic
            val access = backend.nodeActionsFor(target.deviceId)
            if (access != null) NodeActionsDialog(access, target.network, target.radioName, target.nodeId, onDismiss = { actionTarget = null })
            else AlertDialog(onDismissRequest = { actionTarget = null }, text = { Text("This radio is no longer connected") }, confirmButton = { TextButton(onClick = { actionTarget = null }) { Text("Done") } })
        }
        }

    }
}


@Composable
private fun MeshNodeMap(
    nodes: List<MeshNode>, labels: Boolean, darkTiles: Boolean, cluster: Boolean, fitRequest: Int,
    zoomRequest: ZoomRequest?, onZoomConsumed: () -> Unit, focusRequest: Int,
    selected: MeshNode?, onSelect: (MeshNode) -> Unit,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleRevision by remember { mutableIntStateOf(0) }
    var camera by rememberSaveable { mutableStateOf<ArrayList<Double>?>(null) }
    var hasFitted by remember { mutableStateOf(camera != null) }
    val onSelectCurrent by rememberUpdatedState(onSelect)
    val nodesByKey = remember { mutableMapOf<String, MeshNode>() }
    val addedImages = remember { mutableSetOf<String>() }
    var installedCluster by remember { mutableStateOf<Boolean?>(null) }
    val mapView = remember(context) {
        MapView(context).apply {
            onCreate(null)
            // Cluster bubbles are drawn lazily: the renderer asks for "dm-cluster-<count>" as needed.
            addOnStyleImageMissingListener { id ->
                val count = clusterCountFromImageId(id) ?: return@addOnStyleImageMissingListener
                map?.style?.addImage(id, clusterBitmap(context, count))
            }
            getMapAsync { ready ->
                ready.addOnMapClickListener { point ->
                    val screen = ready.projection.toScreenLocation(point)
                    val hit = ready.queryRenderedFeatures(screen, MAP_CLUSTER_LAYER, MAP_NODE_LAYER).firstOrNull()
                        ?: return@addOnMapClickListener false
                    if (hit.hasProperty("point_count")) {
                        val source = ready.style?.getSourceAs<GeoJsonSource>(MAP_NODE_SOURCE)
                        val target = (hit.geometry() as? Point)?.let { LatLng(it.latitude(), it.longitude()) }
                        if (source != null && target != null) {
                            val zoom = source.getClusterExpansionZoom(hit).toDouble().coerceAtLeast(ready.cameraPosition.zoom + 1)
                            ready.animateCamera(CameraUpdateFactory.newLatLngZoom(target, zoom))
                        }
                    } else {
                        hit.getStringProperty("key")?.let(nodesByKey::get)?.let(onSelectCurrent)
                    }
                    true
                }
                camera?.let { saved ->
                    ready.cameraPosition = org.maplibre.android.camera.CameraPosition.Builder()
                        .target(LatLng(saved[0], saved[1])).zoom(saved[2]).bearing(saved[3]).tilt(saved[4]).build()
                }
                ready.addOnCameraIdleListener {
                    val position = ready.cameraPosition
                    position.target?.let { target ->
                        camera = arrayListOf(target.latitude, target.longitude, position.zoom, position.bearing, position.tilt)
                    }
                }
                map = ready
            }
        }
    }
    DisposableEffect(mapView, lifecycle) {
        var started = false
        var resumed = false
        fun sync() {
            val wantsStart = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            val wantsResume = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            if (!wantsResume && resumed) { mapView.onPause(); resumed = false }
            if (!wantsStart && started) { mapView.onStop(); started = false }
            if (wantsStart && !started) { mapView.onStart(); started = true }
            if (wantsResume && !resumed) { mapView.onResume(); resumed = true }
        }
        val observer = LifecycleEventObserver { _, _ -> sync() }
        lifecycle.addObserver(observer)
        sync()
        onDispose {
            lifecycle.removeObserver(observer)
            if (resumed) mapView.onPause()
            if (started) mapView.onStop()
            mapView.onDestroy()
        }
    }
    LaunchedEffect(map, darkTiles) {
        map?.setStyle(Style.Builder().fromJson(mapStyle(darkTiles))) { style ->
            installNodeLayers(style, cluster)
            installedCluster = cluster
            addedImages.clear()
            styleRevision++
        }
    }
    // Clustering is fixed when a GeoJSON source is created, so toggling it rebuilds the node layers.
    LaunchedEffect(map, cluster) {
        val style = map?.style?.takeIf { it.isFullyLoaded } ?: return@LaunchedEffect
        if (installedCluster == cluster) return@LaunchedEffect
        removeNodeLayers(style)
        installNodeLayers(style, cluster)
        installedCluster = cluster
        styleRevision++
    }
    LaunchedEffect(map, nodes, labels, styleRevision) {
        val ready = map ?: return@LaunchedEffect
        if (styleRevision == 0) return@LaunchedEffect
        val style = ready.style ?: return@LaunchedEffect
        nodesByKey.clear()
        val features = nodes.map { node ->
            val imageId = nodeMarkerImageId(node, labels)
            if (addedImages.add(imageId)) style.addImage(imageId, nodeMarkerBitmap(context, node, labels))
            nodesByKey[mapNodeKey(node)] = node
            Feature.fromGeometry(Point.fromLngLat(node.longitude!!, node.latitude!!)).apply {
                addStringProperty("key", mapNodeKey(node))
                addStringProperty("icon", imageId)
                addNumberProperty("sort", if (node.localRadio) 1 else 0)
            }
        }
        style.getSourceAs<GeoJsonSource>(MAP_NODE_SOURCE)?.setGeoJson(FeatureCollection.fromFeatures(features))
        if (!hasFitted && nodes.isNotEmpty()) {
            fitMapNodes(ready, nodes, (80 * context.resources.displayMetrics.density).toInt().coerceAtMost(minOf(mapView.width, mapView.height).coerceAtLeast(0) / 3))
            hasFitted = true
        }
    }
    LaunchedEffect(map, fitRequest) {
        if (fitRequest > 0) map?.let { fitMapNodes(it, nodes, (80 * context.resources.displayMetrics.density).toInt().coerceAtMost(minOf(mapView.width, mapView.height).coerceAtLeast(0) / 3)) }
    }
    // Zoom requests are one-shot: apply, then hand back so a remount never replays them.
    LaunchedEffect(map, zoomRequest) {
        val request = zoomRequest ?: return@LaunchedEffect
        val ready = map ?: return@LaunchedEffect
        ready.animateCamera(CameraUpdateFactory.zoomBy(request.delta))
        onZoomConsumed()
    }
    var lastSelectionKey by rememberSaveable { mutableStateOf<String?>(null) }
    val selectionKey = selected?.let(::mapNodeKey)
    var lastFocusRequest by rememberSaveable { mutableIntStateOf(focusRequest) }
    LaunchedEffect(map, selectionKey, focusRequest) {
        val ready = map ?: return@LaunchedEffect
        val refocus = focusRequest != lastFocusRequest
        if ((selectionKey != lastSelectionKey || refocus) && selected?.hasValidMapPosition() == true) {
            ready.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(selected.latitude!!, selected.longitude!!), 13.0))
        }
        lastSelectionKey = selectionKey
        lastFocusRequest = focusRequest
    }
    AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())
}

private const val MAP_NODE_SOURCE = "dm-nodes"
private const val MAP_NODE_LAYER = "dm-node-chips"
private const val MAP_CLUSTER_LAYER = "dm-node-clusters"

private fun removeNodeLayers(style: Style) {
    style.removeLayer(MAP_NODE_LAYER)
    style.removeLayer(MAP_CLUSTER_LAYER)
    style.removeSource(MAP_NODE_SOURCE)
}

/** Node source (optionally clustered) plus a layer for cluster bubbles and one for individual node chips. */
private fun installNodeLayers(style: Style, cluster: Boolean) {
    style.addSource(
        GeoJsonSource(
            MAP_NODE_SOURCE, FeatureCollection.fromFeatures(emptyList<Feature>()),
            GeoJsonOptions().withCluster(cluster).withClusterRadius(48).withClusterMaxZoom(14),
        ),
    )
    style.addLayer(
        SymbolLayer(MAP_CLUSTER_LAYER, MAP_NODE_SOURCE).withFilter(Expression.has("point_count")).withProperties(
            PropertyFactory.iconImage(Expression.concat(Expression.literal(CLUSTER_IMAGE_PREFIX), Expression.toString(Expression.get("point_count")))),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
        ),
    )
    style.addLayer(
        SymbolLayer(MAP_NODE_LAYER, MAP_NODE_SOURCE).withFilter(Expression.not(Expression.has("point_count"))).withProperties(
            PropertyFactory.iconImage(Expression.get("icon")),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
            PropertyFactory.symbolSortKey(Expression.get("sort")),
        ),
    )
}

private fun fitMapNodes(map: MapLibreMap, nodes: List<MeshNode>, padding: Int) {
    val coordinates = nodes.map { LatLng(it.latitude!!, it.longitude!!) }
    when (coordinates.size) {
        0 -> Unit
        1 -> map.animateCamera(CameraUpdateFactory.newLatLngZoom(coordinates.first(), 11.0))
        else -> {
            if (coordinates.distinct().size == 1) map.animateCamera(CameraUpdateFactory.newLatLngZoom(coordinates.first(), 11.0))
            else map.animateCamera(CameraUpdateFactory.newLatLngBounds(LatLngBounds.Builder().includes(coordinates).build(), padding))
        }
    }
}

private fun mapStyle(dark: Boolean): String = """
    {"version":8,"name":"DualMesh streets","sources":{"osm":{"type":"raster",
    "tiles":["https://tile.openstreetmap.org/{z}/{x}/{y}.png"],"tileSize":256,"maxzoom":19,
    "attribution":"© OpenStreetMap contributors"}},"layers":[
    {"id":"background","type":"background","paint":{"background-color":"${if (dark) "#101820" else "#e8eee8"}"}},
    {"id":"streets","type":"raster","source":"osm","paint":{
    "raster-saturation":${if (dark) -0.5 else -0.1},"raster-brightness-max":${if (dark) 0.55 else 1.0}}}]}
""".trimIndent()
