# Visual design

DualMesh uses a dark Android theme modelled on the Meshtastic Android app: flat neutral surfaces,
a green primary, rounded cards, and a per-node identity colour. It does not copy Meshtastic's
logo or branding, and it does not copy iOS controls.

## Colors

| Name | Value | Function |
| --- | --- | --- |
| Background | `#1A1B26` | App background and surface |
| Surface container | `#242533` / `#2C2D3C` | Cards, sheets, and section panels |
| Primary green | `#67EA94` | Selected controls, links, connected and good states |
| Secondary blue | `#B0C6FF` | MeshCore network highlights |
| Amber | `#E8A33E` | Queued, connecting, and fair signal |
| Red | `#E05252` | Errors, bad signal, and active packet logs |
| Text | `#ECEDF3` and `#C6C6D4` | Main text and secondary text |

### Node identity colour

Every node has a stable colour. Meshtastic nodes use the low 24 bits of the node number;
MeshCore nodes use the first three public-key bytes. The colour fills the node's short-name chip,
tints its card and chat bubbles, and colours its map marker. Chip text switches between black and
white by luminance. A small outlined **MC** or **MT** tag keeps the two meshes distinguishable.

## Layout

- Persistent icon bottom tabs provide navigation; only the selected tab shows its label.
- Channels has one read-only radio/status line; connection actions are in Connections.
- The entire chat heading opens the channel/contact selector using a small chevron.
- Nodes, Map, Settings, and Connections each have their own destination. Nodes and Map show your
  own radios' chips in the title row.
- Settings contains layout preferences and packet logs; there is no separate View menu.
- Messages are grouped by sender. Each group starts with the sender chip, name, and time; bubbles
  are tinted in the sender's colour with a coloured border, and grouped corners tighten.
- Reactions use small chips below the related message.
- The composer is a pill-shaped field with the send action inside it.
- Green, amber, and red show status only.

Phones have **Focused** and **Stacked** layouts. A display width of 720 dp or more uses the
two-pane tablet layout.

The node directory has its own tab. Your own radios are pinned in a **Your radios** section above
**Mesh nodes**. Node cards show the identity chip, last heard, a hop/SNR/RSSI/quality row, and a
hardware, role, and ID footer. Node details open as full-height section cards. The map uses
identity-coloured chip markers, a floating control cluster, a zoom stack, and optional grouping
of nearby markers.

## Android Auto

Android Auto controls the dashboard text, space, color, and template actions. DualMesh supplies
the conversation data and the launcher icon.

The private stationary setup uses a host map surface. It does not copy the phone layout.
DualMesh does not support Apple CarPlay.

## Source files

- Theme: `app/src/main/java/io/dualmesh/app/ui/DualMeshTheme.kt`
- App surfaces: `app/src/main/java/io/dualmesh/app/ui/DualMeshApp.kt`
- System bars: `app/src/main/res/values/styles.xml`
- Android 8.1 system bars: `app/src/main/res/values-v27/styles.xml`
- Launcher icon: `app/src/main/res/drawable/ic_launcher.xml`

## References

- [Apple Human Interface Guidelines](https://developer.apple.com/design/human-interface-guidelines)
- [Apple material guidance](https://developer.apple.com/design/human-interface-guidelines/materials)
- [Apple color guidance](https://developer.apple.com/design/human-interface-guidelines/color)

## Current screenshots

See the [gallery](SCREENSHOTS.md) for current phone/tablet layouts and reproducible, fictional-data
capture instructions. The screenshot build is isolated from the installed app and real radios.
