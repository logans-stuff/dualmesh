package io.dualmesh.app

import android.app.Application
import io.dualmesh.app.car.AndroidAutoMessaging
import io.dualmesh.app.nodes.NewNodeNotifications
import org.maplibre.android.MapLibre

class DualMeshApplication : Application() {
    val manager by lazy { DualMeshManager(applicationContext) }

    lateinit var autoMessaging: AndroidAutoMessaging
        private set

    private lateinit var newNodeNotifications: NewNodeNotifications

    override fun onCreate() {
        super.onCreate()
        MapLibre.getInstance(this)
        autoMessaging = AndroidAutoMessaging(this, manager)
        autoMessaging.start()
        newNodeNotifications = NewNodeNotifications(this, manager).also { it.start() }
        manager.startAutoReconnect()
    }

    override fun onTerminate() {
        autoMessaging.close()
        newNodeNotifications.close()
        manager.close()
        super.onTerminate()
    }
}
