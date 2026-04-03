from __future__ import annotations

from datetime import datetime, timezone
from pathlib import Path
from uuid import uuid4
import xml.etree.ElementTree as ET


OUTPUT = Path(r"C:\Users\Asus\Desktop\Blind\Blind Stick\blind_stick_dfd.drawio")


EXTERNAL_STYLE = (
    "rounded=0;whiteSpace=wrap;html=1;fillColor=#dae8fc;strokeColor=#6c8ebf;"
    "fontStyle=1;fontSize=14;"
)
PROCESS_STYLE = (
    "ellipse;whiteSpace=wrap;html=1;fillColor=#fff2cc;strokeColor=#d6b656;"
    "fontStyle=1;fontSize=14;"
)
STORE_STYLE = (
    "shape=datastore;whiteSpace=wrap;html=1;fillColor=#d5e8d4;strokeColor=#82b366;"
    "fontStyle=1;fontSize=13;"
)
NOTE_STYLE = (
    "rounded=1;whiteSpace=wrap;html=1;fillColor=#f8cecc;strokeColor=#b85450;"
    "fontSize=12;"
)
TITLE_STYLE = (
    "text;html=1;strokeColor=none;fillColor=none;align=center;verticalAlign=middle;"
    "whiteSpace=wrap;fontStyle=1;fontSize=20;"
)
EDGE_STYLE = (
    "edgeStyle=orthogonalEdgeStyle;rounded=0;orthogonalLoop=1;jettySize=auto;"
    "html=1;endArrow=block;endFill=1;fontSize=12;"
)


def add_vertex(root: ET.Element, cell_id: str, value: str, x: int, y: int, w: int, h: int, style: str) -> None:
    cell = ET.SubElement(
        root,
        "mxCell",
        {
            "id": cell_id,
            "value": value,
            "style": style,
            "vertex": "1",
            "parent": "1",
        },
    )
    ET.SubElement(cell, "mxGeometry", {"x": str(x), "y": str(y), "width": str(w), "height": str(h), "as": "geometry"})


def add_edge(root: ET.Element, cell_id: str, value: str, source: str, target: str, style: str = EDGE_STYLE) -> None:
    cell = ET.SubElement(
        root,
        "mxCell",
        {
            "id": cell_id,
            "value": value,
            "style": style,
            "edge": "1",
            "parent": "1",
            "source": source,
            "target": target,
        },
    )
    ET.SubElement(cell, "mxGeometry", {"relative": "1", "as": "geometry"})


def new_page(mxfile: ET.Element, name: str) -> ET.Element:
    diagram = ET.SubElement(mxfile, "diagram", {"id": uuid4().hex[:8], "name": name})
    model = ET.SubElement(
        diagram,
        "mxGraphModel",
        {
            "dx": "1662",
            "dy": "930",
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
            "pageHeight": "1000",
            "math": "0",
            "shadow": "0",
        },
    )
    root = ET.SubElement(model, "root")
    ET.SubElement(root, "mxCell", {"id": "0"})
    ET.SubElement(root, "mxCell", {"id": "1", "parent": "0"})
    return root


def build_symbols_page(root: ET.Element) -> None:
    add_vertex(root, "title", "DFD SYMBOLS - BLIND STICK PROJECT", 430, 30, 520, 40, TITLE_STYLE)
    add_vertex(root, "entity", "External Entity<br><b>Blind User / Caretaker</b>", 120, 160, 210, 70, EXTERNAL_STYLE)
    add_vertex(root, "process", "Process<br><b>Detection / OCR / SOS</b>", 540, 155, 230, 80, PROCESS_STYLE)
    add_vertex(root, "store", "Data Store<br><b>MySQL / Preferences</b>", 980, 160, 230, 70, STORE_STYLE)
    add_edge(root, "flow", "Data Flow", "entity", "process")
    add_edge(root, "flow2", "Stored Data", "process", "store")
    add_vertex(root, "note1", "Rectangle = source or destination of data", 90, 310, 270, 60, NOTE_STYLE)
    add_vertex(root, "note2", "Ellipse = processing activity", 520, 310, 250, 60, NOTE_STYLE)
    add_vertex(root, "note3", "Data store = saved records or preferences", 950, 310, 290, 60, NOTE_STYLE)


def build_level0(root: ET.Element) -> None:
    add_vertex(root, "title", "DFD LEVEL 0 - CONTEXT DIAGRAM", 470, 30, 500, 40, TITLE_STYLE)
    add_vertex(root, "user", "Blind User", 120, 330, 170, 70, EXTERNAL_STYLE)
    add_vertex(root, "caretaker", "Caretaker", 1180, 330, 170, 70, EXTERNAL_STYLE)
    add_vertex(root, "system", "Blind Assist System", 580, 300, 290, 120, PROCESS_STYLE)

    add_edge(root, "e1", "Touch / voice / camera input", "user", "system")
    add_edge(root, "e2", "Spoken guidance / alerts", "system", "user")
    add_edge(root, "e3", "Monitor requests / portal login", "caretaker", "system")
    add_edge(root, "e4", "SOS, location, logs, voice messages", "system", "caretaker")

    add_vertex(root, "note", "The entire Blind Assist solution is represented as a single process in Level 0.", 430, 480, 570, 60, NOTE_STYLE)


def build_level1(root: ET.Element) -> None:
    add_vertex(root, "title", "DFD LEVEL 1 - MAIN PROCESS DECOMPOSITION", 390, 20, 650, 40, TITLE_STYLE)

    add_vertex(root, "user", "Blind User", 50, 390, 160, 60, EXTERNAL_STYLE)
    add_vertex(root, "caretaker", "Caretaker", 1350, 390, 160, 60, EXTERNAL_STYLE)

    add_vertex(root, "p1", "1.0 Capture Input<br>and Detect Objects", 280, 100, 220, 90, PROCESS_STYLE)
    add_vertex(root, "p2", "2.0 OCR and Currency<br>Recognition", 560, 100, 220, 90, PROCESS_STYLE)
    add_vertex(root, "p3", "3.0 Voice Assistant<br>and Emergency Control", 840, 100, 240, 90, PROCESS_STYLE)
    add_vertex(root, "p4", "4.0 Voice Message<br>Handling", 420, 320, 220, 90, PROCESS_STYLE)
    add_vertex(root, "p5", "5.0 Backend Logging<br>and Portal Sync", 760, 320, 240, 90, PROCESS_STYLE)

    add_vertex(root, "d1", "D1 SharedPreferences", 260, 600, 220, 70, STORE_STYLE)
    add_vertex(root, "d2", "D2 MySQL Database", 620, 600, 220, 70, STORE_STYLE)
    add_vertex(root, "d3", "D3 Voice Message Store", 980, 600, 240, 70, STORE_STYLE)

    add_edge(root, "u1", "touch / hold / voice", "user", "p1")
    add_edge(root, "u2", "scan request", "user", "p2")
    add_edge(root, "u3", "SOS / call / assistant command", "user", "p3")
    add_edge(root, "u4", "spoken result", "p1", "user")
    add_edge(root, "u5", "text and currency result", "p2", "user")
    add_edge(root, "u6", "alerts and assistant response", "p3", "user")

    add_edge(root, "i1", "recorded audio", "p3", "p4")
    add_edge(root, "i2", "event logs / location / battery", "p3", "p5")
    add_edge(root, "i3", "voice upload", "p4", "p5")

    add_edge(root, "s1", "session / IP", "p3", "d1")
    add_edge(root, "s2", "read session", "d1", "p3")
    add_edge(root, "s3", "logs / user / SOS", "p5", "d2")
    add_edge(root, "s4", "voice metadata", "p5", "d3")

    add_edge(root, "c1", "live monitor / analytics / messages", "p5", "caretaker")
    add_edge(root, "c2", "portal requests", "caretaker", "p5")


def build_level11(root: ET.Element) -> None:
    add_vertex(root, "title", "DFD LEVEL 1.1 - BLIND USER LEVEL", 470, 20, 500, 40, TITLE_STYLE)
    add_vertex(root, "user", "Blind User", 70, 330, 160, 60, EXTERNAL_STYLE)
    add_vertex(root, "p1", "1.1 Touch / Voice Input", 320, 80, 220, 80, PROCESS_STYLE)
    add_vertex(root, "p2", "1.2 Speech Recognizer", 660, 80, 220, 80, PROCESS_STYLE)
    add_vertex(root, "p3", "1.3 Detection and OCR Engine", 320, 300, 250, 90, PROCESS_STYLE)
    add_vertex(root, "p4", "1.4 Text To Speech Output", 700, 300, 220, 90, PROCESS_STYLE)
    add_vertex(root, "p5", "1.5 SOS / Call / Voice Message", 1030, 300, 260, 90, PROCESS_STYLE)
    add_vertex(root, "d1", "D1 SharedPreferences", 620, 560, 220, 70, STORE_STYLE)

    add_edge(root, "e1", "tap / hold / voice", "user", "p1")
    add_edge(root, "e2", "listen request", "p1", "p2")
    add_edge(root, "e3", "command / scan mode", "p2", "p3")
    add_edge(root, "e4", "object / text result", "p3", "p4")
    add_edge(root, "e5", "speech guidance", "p4", "user")
    add_edge(root, "e6", "emergency actions", "p2", "p5")
    add_edge(root, "e7", "session / IP read-write", "p1", "d1")


def build_level12(root: ET.Element) -> None:
    add_vertex(root, "title", "DFD LEVEL 1.2 - CARETAKER LEVEL", 470, 20, 500, 40, TITLE_STYLE)
    add_vertex(root, "caretaker", "Caretaker", 70, 330, 160, 60, EXTERNAL_STYLE)
    add_vertex(root, "p1", "2.1 Caretaker Login", 320, 90, 220, 80, PROCESS_STYLE)
    add_vertex(root, "p2", "2.2 Live Monitor Page", 650, 90, 220, 80, PROCESS_STYLE)
    add_vertex(root, "p3", "2.3 Activity Analytics", 980, 90, 220, 80, PROCESS_STYLE)
    add_vertex(root, "p4", "2.4 Communication Hub", 480, 320, 240, 80, PROCESS_STYLE)
    add_vertex(root, "p5", "2.5 Voice Delete / Playback", 860, 320, 250, 80, PROCESS_STYLE)
    add_vertex(root, "d1", "D2 MySQL Database", 540, 570, 220, 70, STORE_STYLE)
    add_vertex(root, "d2", "D3 Voice Files", 900, 570, 220, 70, STORE_STYLE)

    add_edge(root, "e1", "email / password", "caretaker", "p1")
    add_edge(root, "e2", "dashboard access", "p1", "p2")
    add_edge(root, "e3", "log filters / review", "caretaker", "p3")
    add_edge(root, "e4", "message review", "caretaker", "p4")
    add_edge(root, "e5", "monitor data", "d1", "p2")
    add_edge(root, "e6", "analytics data", "d1", "p3")
    add_edge(root, "e7", "voice metadata", "d1", "p4")
    add_edge(root, "e8", "file access", "d2", "p5")
    add_edge(root, "e9", "play / delete actions", "p4", "p5")


def build_level13(root: ET.Element) -> None:
    add_vertex(root, "title", "DFD LEVEL 1.3 - BACKEND LEVEL", 500, 20, 460, 40, TITLE_STYLE)
    add_vertex(root, "p1", "3.1 Validate Caretaker Session", 230, 90, 250, 80, PROCESS_STYLE)
    add_vertex(root, "p2", "3.2 Fetch Linked User Context", 560, 90, 250, 80, PROCESS_STYLE)
    add_vertex(root, "p3", "3.3 Store Location / Event / Battery", 890, 90, 280, 80, PROCESS_STYLE)
    add_vertex(root, "p4", "3.4 Upload Voice Message", 390, 320, 240, 80, PROCESS_STYLE)
    add_vertex(root, "p5", "3.5 Serve Live JSON / Voice JSON", 760, 320, 260, 80, PROCESS_STYLE)

    add_vertex(root, "d1", "D1 care_taker", 80, 590, 170, 70, STORE_STYLE)
    add_vertex(root, "d2", "D2 users", 300, 590, 170, 70, STORE_STYLE)
    add_vertex(root, "d3", "D3 location_logs", 520, 590, 190, 70, STORE_STYLE)
    add_vertex(root, "d4", "D4 voice_messages", 770, 590, 210, 70, STORE_STYLE)
    add_vertex(root, "d5", "D5 tbl_sos", 1040, 590, 170, 70, STORE_STYLE)

    add_edge(root, "e1", "auth check", "d1", "p1")
    add_edge(root, "e2", "caretaker phone link", "p1", "p2")
    add_edge(root, "e3", "linked user lookup", "d2", "p2")
    add_edge(root, "e4", "logs / battery / GPS", "p3", "d3")
    add_edge(root, "e5", "SOS state", "p3", "d5")
    add_edge(root, "e6", "voice filename", "p4", "d4")
    add_edge(root, "e7", "context + logs + messages", "p2", "p5")
    add_edge(root, "e8", "live data response", "p3", "p5")
    add_edge(root, "e9", "voice response", "p4", "p5")


def indent(elem: ET.Element, level: int = 0) -> None:
    i = "\n" + level * "  "
    if len(elem):
        if not elem.text or not elem.text.strip():
            elem.text = i + "  "
        for child in elem:
            indent(child, level + 1)
        if not child.tail or not child.tail.strip():
            child.tail = i
    if level and (not elem.tail or not elem.tail.strip()):
        elem.tail = i


def main() -> None:
    mxfile = ET.Element(
        "mxfile",
        {
            "host": "app.diagrams.net",
            "modified": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%S.%fZ"),
            "agent": "Codex",
            "version": "24.7.17",
            "type": "device",
        },
    )

    build_symbols_page(new_page(mxfile, "DFD Symbols"))
    build_level0(new_page(mxfile, "DFD Level 0"))
    build_level1(new_page(mxfile, "DFD Level 1"))
    build_level11(new_page(mxfile, "DFD Level 1.1 Blind User"))
    build_level12(new_page(mxfile, "DFD Level 1.2 Caretaker"))
    build_level13(new_page(mxfile, "DFD Level 1.3 Backend"))

    indent(mxfile)
    OUTPUT.write_text(ET.tostring(mxfile, encoding="unicode"), encoding="utf-8")
    print(f"Wrote {OUTPUT}")


if __name__ == "__main__":
    main()
