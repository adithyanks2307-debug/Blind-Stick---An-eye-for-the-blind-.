import xml.etree.ElementTree as ET
from pathlib import Path


MXFILE_ATTRS = {
    "compressed": "false",
    "host": "app.diagrams.net",
    "modified": "2026-03-31T22:15:00.000Z",
    "agent": "Codex",
    "version": "24.7.17",
    "type": "device",
}

GRAPH_ATTRS = {
    "dx": "1450",
    "dy": "900",
    "grid": "1",
    "gridSize": "10",
    "guides": "1",
    "tooltips": "1",
    "connect": "1",
    "arrows": "1",
    "fold": "1",
    "page": "1",
    "pageScale": "1",
    "pageWidth": "1600",
    "pageHeight": "1200",
    "math": "0",
    "shadow": "0",
}

STYLE_ENTITY = (
    "rounded=0;whiteSpace=wrap;html=1;fillColor=#dae8fc;strokeColor=#6c8ebf;"
    "fontStyle=1;fontSize=14;"
)
STYLE_PROCESS = (
    "ellipse;whiteSpace=wrap;html=1;fillColor=#d5e8d4;strokeColor=#82b366;"
    "fontStyle=1;fontSize=14;"
)
STYLE_STORE = (
    "shape=datastore;whiteSpace=wrap;html=1;fillColor=#fff2cc;strokeColor=#d6b656;"
    "fontStyle=1;fontSize=13;"
)
STYLE_EDGE = (
    "edgeStyle=orthogonalEdgeStyle;rounded=0;orthogonalLoop=1;jettySize=auto;"
    "html=1;endArrow=block;endFill=1;strokeWidth=1.5;"
)
STYLE_TITLE = (
    "text;html=1;strokeColor=none;fillColor=none;align=left;verticalAlign=middle;"
    "whiteSpace=wrap;rounded=0;fontSize=20;fontStyle=1;"
)


class DiagramBuilder:
    def __init__(self, name: str, page_id: str):
        self.diagram = ET.Element("diagram", {"id": page_id, "name": name})
        self.graph = ET.SubElement(self.diagram, "mxGraphModel", GRAPH_ATTRS)
        self.root = ET.SubElement(self.graph, "root")
        ET.SubElement(self.root, "mxCell", {"id": "0"})
        ET.SubElement(self.root, "mxCell", {"id": "1", "parent": "0"})
        self.next_id = 2

    def _new_id(self) -> str:
        value = str(self.next_id)
        self.next_id += 1
        return value

    def add_vertex(self, value: str, x: int, y: int, w: int, h: int, style: str) -> str:
        cell_id = self._new_id()
        cell = ET.SubElement(
            self.root,
            "mxCell",
            {
                "id": cell_id,
                "value": value,
                "style": style,
                "vertex": "1",
                "parent": "1",
            },
        )
        ET.SubElement(
            cell,
            "mxGeometry",
            {"x": str(x), "y": str(y), "width": str(w), "height": str(h), "as": "geometry"},
        )
        return cell_id

    def add_edge(self, value: str, source: str, target: str) -> str:
        cell_id = self._new_id()
        cell = ET.SubElement(
            self.root,
            "mxCell",
            {
                "id": cell_id,
                "value": value,
                "style": STYLE_EDGE,
                "edge": "1",
                "parent": "1",
                "source": source,
                "target": target,
            },
        )
        ET.SubElement(cell, "mxGeometry", {"relative": "1", "as": "geometry"})
        return cell_id

    def add_title(self, value: str) -> None:
        self.add_vertex(value, 40, 20, 900, 30, STYLE_TITLE)


def build_level_0() -> ET.Element:
    builder = DiagramBuilder("DFD Level 0", "blind-dfd-level-0")
    builder.add_title("DFD Level 0 (Context Diagram) - Blind Stick: An Eye for the Blind")

    blind_user = builder.add_vertex("Blind User", 70, 290, 180, 80, STYLE_ENTITY)
    caretaker = builder.add_vertex("Caretaker", 1220, 290, 180, 80, STYLE_ENTITY)
    system = builder.add_vertex(
        "Blind Assist System",
        530,
        220,
        380,
        220,
        STYLE_PROCESS,
    )

    builder.add_edge("Voice commands / touch gestures / camera input", blind_user, system)
    builder.add_edge("Speech guidance / obstacle alerts / OCR output", system, blind_user)
    builder.add_edge("Login / monitoring request / message access", caretaker, system)
    builder.add_edge("SOS alerts / location / battery / activity / voice messages", system, caretaker)
    return builder.diagram


def build_level_1() -> ET.Element:
    builder = DiagramBuilder("DFD Level 1", "blind-dfd-level-1")
    builder.add_title("DFD Level 1 - Blind Assist System")

    blind_user = builder.add_vertex("Blind User", 40, 350, 170, 80, STYLE_ENTITY)
    caretaker = builder.add_vertex("Caretaker", 1360, 350, 170, 80, STYLE_ENTITY)

    p1 = builder.add_vertex("1.0 Authentication and Session Management", 280, 100, 250, 110, STYLE_PROCESS)
    p2 = builder.add_vertex("2.0 Environment Detection and Guidance", 620, 100, 250, 110, STYLE_PROCESS)
    p3 = builder.add_vertex("3.0 OCR and Currency Recognition", 960, 100, 250, 110, STYLE_PROCESS)
    p4 = builder.add_vertex("4.0 Voice Messaging and SOS Handling", 450, 520, 280, 110, STYLE_PROCESS)
    p5 = builder.add_vertex("5.0 Caretaker Monitoring and Analytics", 980, 520, 300, 110, STYLE_PROCESS)

    d1 = builder.add_vertex("D1 Local Settings and Session", 300, 300, 220, 90, STYLE_STORE)
    d2 = builder.add_vertex("D2 MySQL Portal Database", 820, 320, 240, 90, STYLE_STORE)
    d3 = builder.add_vertex("D3 Voice Message Storage", 1180, 320, 240, 90, STYLE_STORE)

    builder.add_edge("IP setup / login / saved session", blind_user, p1)
    builder.add_edge("Session restored / app ready state", p1, blind_user)
    builder.add_edge("Read and save preferences", p1, d1)

    builder.add_edge("Camera frames / surroundings", blind_user, p2)
    builder.add_edge("Detected objects / spoken warnings", p2, blind_user)
    builder.add_edge("Detection logs", p2, d2)

    builder.add_edge("Scan command / image frame", blind_user, p3)
    builder.add_edge("Read text / currency value", p3, blind_user)
    builder.add_edge("OCR and currency history", p3, d2)

    builder.add_edge("Hold to record / SOS / call caretaker", blind_user, p4)
    builder.add_edge("Upload voice / SOS status / live location", p4, d2)
    builder.add_edge("Voice file save", p4, d3)

    builder.add_edge("Portal login / monitor / analytics request", caretaker, p5)
    builder.add_edge("Live monitor / charts / voice gallery / alerts", p5, caretaker)
    builder.add_edge("Read logs / user state / SOS", d2, p5)
    builder.add_edge("Fetch voice recordings", d3, p5)

    return builder.diagram


def build_level_11() -> ET.Element:
    builder = DiagramBuilder("DFD Level 1.1 Blind User Level", "blind-dfd-level-11")
    builder.add_title("DFD Level 1.1 - Blind User Level")

    blind_user = builder.add_vertex("Blind User", 50, 330, 170, 80, STYLE_ENTITY)
    p1 = builder.add_vertex("1.1 Receive Voice or Touch Command", 280, 100, 250, 100, STYLE_PROCESS)
    p2 = builder.add_vertex("1.2 Capture Camera or Sensor Input", 620, 100, 250, 100, STYLE_PROCESS)
    p3 = builder.add_vertex("1.3 Detect Object / OCR / Currency", 980, 100, 280, 100, STYLE_PROCESS)
    p4 = builder.add_vertex("1.4 Speak Guidance and Safety Alerts", 420, 500, 280, 110, STYLE_PROCESS)
    p5 = builder.add_vertex("1.5 Record and Send Voice Message", 900, 500, 280, 110, STYLE_PROCESS)

    d1 = builder.add_vertex("D1 Saved IP, Login Session, User Preferences", 270, 310, 290, 90, STYLE_STORE)
    d2 = builder.add_vertex("D2 Activity and Location Database", 720, 310, 260, 90, STYLE_STORE)
    d3 = builder.add_vertex("D3 Voice Message Storage", 1090, 310, 250, 90, STYLE_STORE)

    builder.add_edge("Scan / read / record / SOS command", blind_user, p1)
    builder.add_edge("Load saved settings", d1, p1)
    builder.add_edge("Trigger capture", p1, p2)
    builder.add_edge("Camera frame / sensor data", p2, p3)
    builder.add_edge("Detected result / scan result", p3, p4)
    builder.add_edge("Speech output / vibration cue", p4, blind_user)
    builder.add_edge("User holds screen to record", blind_user, p5)
    builder.add_edge("Voice file and event log", p5, d3)
    builder.add_edge("Location / battery / activity update", p3, d2)
    builder.add_edge("SOS / voice message metadata", p5, d2)

    return builder.diagram


def build_level_12() -> ET.Element:
    builder = DiagramBuilder("DFD Level 1.2 Caretaker Level", "blind-dfd-level-12")
    builder.add_title("DFD Level 1.2 - Caretaker Level")

    caretaker = builder.add_vertex("Caretaker", 60, 320, 180, 80, STYLE_ENTITY)
    p1 = builder.add_vertex("2.1 Login and Session Validation", 320, 90, 270, 100, STYLE_PROCESS)
    p2 = builder.add_vertex("2.2 View Live Monitor", 690, 90, 240, 100, STYLE_PROCESS)
    p3 = builder.add_vertex("2.3 Review Analytics and Activity History", 1020, 90, 320, 100, STYLE_PROCESS)
    p4 = builder.add_vertex("2.4 Access Voice Messages and SOS Alerts", 620, 500, 330, 110, STYLE_PROCESS)

    d1 = builder.add_vertex("D1 Caretaker Account and User Linkage", 330, 310, 280, 90, STYLE_STORE)
    d2 = builder.add_vertex("D2 User Logs, Location, Battery, SOS", 770, 310, 280, 90, STYLE_STORE)
    d3 = builder.add_vertex("D3 Voice Message Files", 1140, 310, 240, 90, STYLE_STORE)

    builder.add_edge("Email and password", caretaker, p1)
    builder.add_edge("Session granted", p1, caretaker)
    builder.add_edge("Check caretaker credentials", p1, d1)

    builder.add_edge("Open live monitor", caretaker, p2)
    builder.add_edge("Latest location / battery / recent activity", p2, caretaker)
    builder.add_edge("Read live user state", d2, p2)

    builder.add_edge("Analytics request / filter by date", caretaker, p3)
    builder.add_edge("Charts / hotspots / log history", p3, caretaker)
    builder.add_edge("Fetch event history", d2, p3)

    builder.add_edge("Open communication hub", caretaker, p4)
    builder.add_edge("Voice gallery / SOS alert history", p4, caretaker)
    builder.add_edge("Read message metadata", d2, p4)
    builder.add_edge("Fetch audio files", d3, p4)

    return builder.diagram


def build_level_13() -> ET.Element:
    builder = DiagramBuilder("DFD Level 1.3 Backend Level", "blind-dfd-level-13")
    builder.add_title("DFD Level 1.3 - Backend Level")

    app = builder.add_vertex("Android App", 50, 330, 170, 80, STYLE_ENTITY)
    portal = builder.add_vertex("Caretaker Portal", 1360, 330, 170, 80, STYLE_ENTITY)

    p1 = builder.add_vertex("3.1 Validate Login and Link User", 280, 80, 270, 100, STYLE_PROCESS)
    p2 = builder.add_vertex("3.2 Store Location, Battery, and Events", 630, 80, 320, 100, STYLE_PROCESS)
    p3 = builder.add_vertex("3.3 Store SOS and Voice Messages", 1040, 80, 280, 100, STYLE_PROCESS)
    p4 = builder.add_vertex("3.4 Serve Live Monitor Data", 420, 500, 280, 110, STYLE_PROCESS)
    p5 = builder.add_vertex("3.5 Serve Analytics and Message Data", 900, 500, 320, 110, STYLE_PROCESS)

    d1 = builder.add_vertex("D1 care_taker and users tables", 250, 300, 290, 90, STYLE_STORE)
    d2 = builder.add_vertex("D2 location_logs and tbl_sos", 660, 300, 270, 90, STYLE_STORE)
    d3 = builder.add_vertex("D3 voice_messages table and files", 1080, 300, 290, 90, STYLE_STORE)

    builder.add_edge("Login / saved session check", app, p1)
    builder.add_edge("Credential result", p1, app)
    builder.add_edge("Read caretaker and user linkage", p1, d1)

    builder.add_edge("Location / battery / obstacle / OCR events", app, p2)
    builder.add_edge("Save activity log", p2, d2)

    builder.add_edge("SOS / uploaded voice file", app, p3)
    builder.add_edge("Save message record and file", p3, d3)
    builder.add_edge("Save SOS state", p3, d2)

    builder.add_edge("Live monitor request", portal, p4)
    builder.add_edge("Latest linked-user status", p4, portal)
    builder.add_edge("Read linked account", d1, p4)
    builder.add_edge("Read latest activity and location", d2, p4)

    builder.add_edge("Analytics / messages request", portal, p5)
    builder.add_edge("Charts / logs / voice list / downloads", p5, portal)
    builder.add_edge("Read event history", d2, p5)
    builder.add_edge("Read voice metadata and files", d3, p5)

    return builder.diagram


def main() -> None:
    mxfile = ET.Element("mxfile", MXFILE_ATTRS)
    pages = [
        build_level_0(),
        build_level_1(),
        build_level_11(),
        build_level_12(),
        build_level_13(),
    ]
    for page in pages:
        mxfile.append(page)

    tree = ET.ElementTree(mxfile)
    ET.indent(tree, space="  ")
    for filename in ["blind_stick_dfd.drawio", "blind_stick_dfd.xml"]:
        output = Path(filename)
        tree.write(output, encoding="utf-8", xml_declaration=True)


if __name__ == "__main__":
    main()
