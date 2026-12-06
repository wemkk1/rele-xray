"""Rebuild the Russian offline lookup asset. Requires pyshp and shapely."""

import gzip
import io
import json
import re
import time
import urllib.request
import zipfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import shapefile
from shapely.geometry import Point, mapping, shape
from shapely.strtree import STRtree
from shapely.validation import make_valid

BOUNDARIES = "https://naturalearth.s3.amazonaws.com/10m_cultural/ne_10m_admin_1_states_provinces.zip"
CITIES = "https://download.geonames.org/export/dump/cities500.zip"
RUSSIAN_NAMES = "https://download.geonames.org/export/dump/alternatenames/RU.zip"
OUTPUT = Path(__file__).resolve().parents[1] / "app/src/main/assets/offline_ru_geo.json.gz"


def fetch(url):
    for attempt in range(3):
        try:
            with urllib.request.urlopen(url, timeout=45) as response:
                return zipfile.ZipFile(io.BytesIO(response.read()))
        except OSError:
            if attempt == 2:
                raise
            time.sleep(attempt + 1)


def polygons(geometry):
    if geometry.geom_type == "Polygon":
        yield geometry
    elif hasattr(geometry, "geoms"):
        for item in geometry.geoms:
            yield from polygons(item)


def ring_coordinates(ring):
    return [[round(x, 5), round(y, 5)] for x, y in ring]


def main():
    with ThreadPoolExecutor(max_workers=3) as pool:
        boundaries_zip, cities_zip, names_zip = pool.map(fetch, [BOUNDARIES, CITIES, RUSSIAN_NAMES])
    stem = "ne_10m_admin_1_states_provinces"
    records = shapefile.Reader(
        shp=io.BytesIO(boundaries_zip.read(stem + ".shp")),
        shx=io.BytesIO(boundaries_zip.read(stem + ".shx")),
        dbf=io.BytesIO(boundaries_zip.read(stem + ".dbf")),
    )
    regions = []
    geometries = []
    for entry in records.iterShapeRecords():
        properties = entry.record.as_dict()
        code = properties["iso_3166_2"]
        if properties["adm0_a3"] != "RUS" or not re.fullmatch(r"RU-[A-Z]{2,3}", code):
            continue
        parts = list(polygons(make_valid(shape(entry.shape.__geo_interface__))))
        if not parts:
            continue
        region_name = properties.get("name_ru") or properties["name"]
        geometries.append(parts[0] if len(parts) == 1 else shape({
            "type": "MultiPolygon",
            "coordinates": [mapping(part)["coordinates"] for part in parts],
        }))
        regions.append([
            code, region_name,
            [[ring_coordinates(ring) for ring in mapping(part)["coordinates"]] for part in parts],
            [],
        ])
    index = STRtree(geometries)
    russian_names = {}
    with names_zip.open("RU.txt") as stream:
        for line in stream:
            fields = line.decode("utf-8").rstrip("\r\n").split("\t")
            if len(fields) >= 8 and fields[2] == "ru" and not any(fields[5:8]):
                current = russian_names.get(fields[1])
                if current is None or fields[4] == "1":
                    russian_names[fields[1]] = fields[3]
    with cities_zip.open("cities500.txt") as stream:
        for line in stream:
            fields = line.decode("utf-8").rstrip("\r\n").split("\t")
            if fields[8] != "RU" or fields[7] not in {"PPL", "PPLA", "PPLA2", "PPLA3", "PPLA4", "PPLC"}:
                continue
            latitude, longitude = float(fields[4]), float(fields[5])
            point = Point(longitude, latitude)
            matches = index.query(point, predicate="covered_by")
            if not len(matches):
                continue
            name = russian_names.get(fields[0], fields[1])
            regions[int(matches[0])][3].append([name, latitude, longitude])
    assert len(regions) >= 80 and sum(len(region[3]) for region in regions) > 1000
    payload = json.dumps(regions, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    OUTPUT.write_bytes(gzip.compress(payload, mtime=0))
    print(f"{OUTPUT.name}: {len(regions)} regions, {sum(len(region[3]) for region in regions)} places")


if __name__ == "__main__":
    main()
