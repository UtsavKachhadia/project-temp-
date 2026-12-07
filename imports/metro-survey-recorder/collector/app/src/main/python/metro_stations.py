"""
Metro stations dataset for Ahmedabad–Gandhinagar Metro network.
Chaquopy parity module matching in.metroroute.recorder.data.MetroStationRepository.
"""

from dataclasses import dataclass, field
from enum import Enum
from typing import List, Optional, Dict


class MetroLine(str, Enum):
    NORTH_SOUTH = "RED"
    EAST_WEST = "BLUE"
    PHASE_2_MAIN = "YELLOW"
    PHASE_2_BRANCH = "VIOLET"

    @property
    def display_name(self) -> str:
        names = {
            MetroLine.NORTH_SOUTH: "North-South Corridor",
            MetroLine.EAST_WEST: "East-West Corridor",
            MetroLine.PHASE_2_MAIN: "Phase 2 Main Line",
            MetroLine.PHASE_2_BRANCH: "Phase 2 GIFT City Branch"
        }
        return names.get(self, self.value)

    @property
    def color_hex(self) -> str:
        colors = {
            MetroLine.NORTH_SOUTH: "#F52532",
            MetroLine.EAST_WEST: "#0983CE",
            MetroLine.PHASE_2_MAIN: "#F2CB00",
            MetroLine.PHASE_2_BRANCH: "#9C27B0"
        }
        return colors.get(self, "#000000")


@dataclass
class MetroStation:
    id: str
    name: str
    primary_line: MetroLine
    lines: List[MetroLine]
    latitude: float
    longitude: float
    radius_m: float = 50.0
    is_operational: bool = True
    is_interchange: bool = False
    layout: Optional[str] = "Elevated"


ALL_STATIONS: List[MetroStation] = [
    # Phase 1: North-South Corridor (Red Line) - 15 stations
    MetroStation("ns-apmc", "APMC", MetroLine.NORTH_SOUTH, [MetroLine.NORTH_SOUTH], 22.99773, 72.53725),
    MetroStation("ns-jivraj", "Jivraj Park", MetroLine.NORTH_SOUTH, [MetroLine.NORTH_SOUTH], 23.00551, 72.53357),
    MetroStation("ns-rajiv", "Rajiv Nagar", MetroLine.NORTH_SOUTH, [MetroLine.NORTH_SOUTH], 23.00973, 72.53686),
    MetroStation("ns-shreyas", "Shreyas", MetroLine.NORTH_SOUTH, [MetroLine.NORTH_SOUTH], 23.01364, 72.54944),
    MetroStation("ns-paldi", "Paldi", MetroLine.NORTH_SOUTH, [MetroLine.NORTH_SOUTH], 23.01846, 72.56216),
    MetroStation("ns-gandhigram", "Gandhigram", MetroLine.NORTH_SOUTH, [MetroLine.NORTH_SOUTH], 23.02667, 72.56890),
    MetroStation("int-old-high-court", "Old High Court", MetroLine.NORTH_SOUTH, [MetroLine.NORTH_SOUTH, MetroLine.EAST_WEST], 23.03733, 72.56704, is_interchange=True),
    MetroStation("ns-usmanpura", "Usmanpura", MetroLine.NORTH_SOUTH, [MetroLine.NORTH_SOUTH], 23.04600, 72.56498),
    MetroStation("ns-vijay-nagar", "Vijay Nagar", MetroLine.NORTH_SOUTH, [MetroLine.NORTH_SOUTH], 23.05618, 72.56239),
    MetroStation("ns-vadaj", "Vadaj", MetroLine.NORTH_SOUTH, [MetroLine.NORTH_SOUTH], 23.06766, 72.56580),
    MetroStation("ns-ranip", "Ranip", MetroLine.NORTH_SOUTH, [MetroLine.NORTH_SOUTH], 23.06774, 72.57410),
    MetroStation("ns-sabarmati-rly", "Sabarmati Railway Station", MetroLine.NORTH_SOUTH, [MetroLine.NORTH_SOUTH], 23.06950, 72.58630),
    MetroStation("ns-aec", "AEC", MetroLine.NORTH_SOUTH, [MetroLine.NORTH_SOUTH], 23.07511, 72.59321),
    MetroStation("ns-sabarmati", "Sabarmati", MetroLine.NORTH_SOUTH, [MetroLine.NORTH_SOUTH], 23.08564, 72.59228),
    MetroStation("int-motera-stadium", "Motera Stadium", MetroLine.NORTH_SOUTH, [MetroLine.NORTH_SOUTH, MetroLine.PHASE_2_MAIN], 23.09654, 72.60071, is_interchange=True),

    # Phase 1: East-West Corridor (Blue Line) - 17 additional unique stations
    MetroStation("ew-thaltej-gam", "Thaltej Gam", MetroLine.EAST_WEST, [MetroLine.EAST_WEST], 23.05040, 72.50780),
    MetroStation("ew-thaltej", "Thaltej", MetroLine.EAST_WEST, [MetroLine.EAST_WEST], 23.04974, 72.51621),
    MetroStation("ew-doordarshan", "Doordarshan Kendra", MetroLine.EAST_WEST, [MetroLine.EAST_WEST], 23.04817, 72.52447),
    MetroStation("ew-gurukul", "Gurukul Road", MetroLine.EAST_WEST, [MetroLine.EAST_WEST], 23.04587, 72.53493),
    MetroStation("ew-gujarat-univ", "Gujarat University", MetroLine.EAST_WEST, [MetroLine.EAST_WEST], 23.04486, 72.54361),
    MetroStation("ew-commerce-six", "Commerce Six Road", MetroLine.EAST_WEST, [MetroLine.EAST_WEST], 23.04070, 72.55302),
    MetroStation("ew-sp-stadium", "SP Stadium", MetroLine.EAST_WEST, [MetroLine.EAST_WEST], 23.03987, 72.56164),
    MetroStation("ew-shahpur", "Shahpur", MetroLine.EAST_WEST, [MetroLine.EAST_WEST], 23.03920, 72.58124, layout="Underground"),
    MetroStation("ew-gheekanta", "Gheekanta", MetroLine.EAST_WEST, [MetroLine.EAST_WEST], 23.02860, 72.58683, layout="Underground"),
    MetroStation("ew-kalupur-rly", "Kalupur Railway Station", MetroLine.EAST_WEST, [MetroLine.EAST_WEST], 23.02512, 72.60305, layout="Underground"),
    MetroStation("ew-kankaria-east", "Kankaria East", MetroLine.EAST_WEST, [MetroLine.EAST_WEST], 23.01520, 72.60442, layout="Underground"),
    MetroStation("ew-apparel-park", "Apparel Park", MetroLine.EAST_WEST, [MetroLine.EAST_WEST], 23.01069, 72.61807),
    MetroStation("ew-amraiwadi", "Amraiwadi", MetroLine.EAST_WEST, [MetroLine.EAST_WEST], 23.00776, 72.62866),
    MetroStation("ew-rabari-colony", "Rabari Colony", MetroLine.EAST_WEST, [MetroLine.EAST_WEST], 23.00553, 72.63545),
    MetroStation("ew-vastral", "Vastral", MetroLine.EAST_WEST, [MetroLine.EAST_WEST], 23.00360, 72.64761),
    MetroStation("ew-nirant-cross", "Nirant Cross Road", MetroLine.EAST_WEST, [MetroLine.EAST_WEST], 22.99982, 72.65891),
    MetroStation("ew-vastral-gam", "Vastral Gam", MetroLine.EAST_WEST, [MetroLine.EAST_WEST], 22.99724, 72.66766),

    # Phase 2: Main Line (Yellow Line) - 20 additional unique stations
    MetroStation("p2-koteshwar", "Koteshwar Road", MetroLine.PHASE_2_MAIN, [MetroLine.PHASE_2_MAIN], 23.10595, 72.60091),
    MetroStation("p2-vishwakarma", "Vishwakarma College", MetroLine.PHASE_2_MAIN, [MetroLine.PHASE_2_MAIN], 23.11447, 72.60613),
    MetroStation("p2-tapovan", "Tapovan Circle", MetroLine.PHASE_2_MAIN, [MetroLine.PHASE_2_MAIN], 23.12013, 72.61324),
    MetroStation("p2-narmada-canal", "Narmada Canal", MetroLine.PHASE_2_MAIN, [MetroLine.PHASE_2_MAIN], 23.12516, 72.61957),
    MetroStation("p2-koba-circle", "Koba Circle", MetroLine.PHASE_2_MAIN, [MetroLine.PHASE_2_MAIN], 23.13226, 72.62849),
    MetroStation("p2-juna-koba", "Juna Koba", MetroLine.PHASE_2_MAIN, [MetroLine.PHASE_2_MAIN], 23.14182, 72.63361),
    MetroStation("p2-koba-gam", "Koba Gam", MetroLine.PHASE_2_MAIN, [MetroLine.PHASE_2_MAIN], 23.14655, 72.64120),
    MetroStation("int-gnlu", "GNLU", MetroLine.PHASE_2_MAIN, [MetroLine.PHASE_2_MAIN, MetroLine.PHASE_2_BRANCH], 23.15440, 72.64740, is_interchange=True),
    MetroStation("p2-raysan", "Raysan", MetroLine.PHASE_2_MAIN, [MetroLine.PHASE_2_MAIN], 23.16710, 72.64250),
    MetroStation("p2-randesan", "Randesan", MetroLine.PHASE_2_MAIN, [MetroLine.PHASE_2_MAIN], 23.17910, 72.64730),
    MetroStation("p2-dholakuva", "Dholakuva Circle", MetroLine.PHASE_2_MAIN, [MetroLine.PHASE_2_MAIN], 23.18730, 72.64680),
    MetroStation("p2-infocity", "Infocity", MetroLine.PHASE_2_MAIN, [MetroLine.PHASE_2_MAIN], 23.19200, 72.63430),
    MetroStation("p2-sector-1", "Sector 1", MetroLine.PHASE_2_MAIN, [MetroLine.PHASE_2_MAIN], 23.19990, 72.64460),
    MetroStation("p2-sector-10a", "Sector 10A", MetroLine.PHASE_2_MAIN, [MetroLine.PHASE_2_MAIN], 23.21090, 72.64639),
    MetroStation("p2-sachivalaya", "Sachivalaya", MetroLine.PHASE_2_MAIN, [MetroLine.PHASE_2_MAIN], 23.21510, 72.65651),
    MetroStation("p2-akshardham", "Akshardham", MetroLine.PHASE_2_MAIN, [MetroLine.PHASE_2_MAIN], 23.22368, 72.66418),
    MetroStation("p2-juna-sachivalaya", "Juna Sachivalaya", MetroLine.PHASE_2_MAIN, [MetroLine.PHASE_2_MAIN], 23.22893, 72.65942),
    MetroStation("p2-sector-16", "Sector 16", MetroLine.PHASE_2_MAIN, [MetroLine.PHASE_2_MAIN], 23.23388, 72.65017),
    MetroStation("p2-sector-24", "Sector 24", MetroLine.PHASE_2_MAIN, [MetroLine.PHASE_2_MAIN], 23.24215, 72.64387),
    MetroStation("p2-mahatma-mandir", "Mahatma Mandir", MetroLine.PHASE_2_MAIN, [MetroLine.PHASE_2_MAIN], 23.23232, 72.63140),

    # Phase 2: Branch Line (Violet Line - GIFT City Branch) - 2 additional unique stations
    MetroStation("p2b-pdpu", "PDPU", MetroLine.PHASE_2_BRANCH, [MetroLine.PHASE_2_BRANCH], 23.15490, 72.66120),
    MetroStation("p2b-gift-city", "GIFT City", MetroLine.PHASE_2_BRANCH, [MetroLine.PHASE_2_BRANCH], 23.15336, 72.68555)
]

_BY_ID: Dict[str, MetroStation] = {s.id: s for s in ALL_STATIONS}
_BY_NAME: Dict[str, MetroStation] = {s.name.lower(): s for s in ALL_STATIONS}


def find_by_id(station_id: str) -> Optional[MetroStation]:
    return _BY_ID.get(station_id)


def find_by_name(name: str) -> Optional[MetroStation]:
    return _BY_NAME.get(name.lower())


def get_stations_by_line(line: MetroLine) -> List[MetroStation]:
    return [s for s in ALL_STATIONS if line in s.lines]
