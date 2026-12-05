"""Cuts the pilot area out of a Copernicus GLO-30 tile into a local-metre height grid.

Usage: python elevation.py <tile.tif> <output.json>
Needs numpy, tifffile and imagecodecs.

GLO-30 is a surface model: it includes roofs and tree tops. The ground used by the
game is therefore an ESTIMATE: a low-percentile filter followed by smoothing.
"""
import json
import math
import sys

import numpy as np
import tifffile

ORIGIN_LAT, ORIGIN_LON = 10.7828, 79.1318
HALF, SPACING = 800.0, 10.0


def metres_per_degree(lat):
    p = math.radians(lat)
    return (111132.92 - 559.82 * math.cos(2 * p) + 1.175 * math.cos(4 * p),
            111412.84 * math.cos(p) - 93.5 * math.cos(3 * p))


def main(tile, output):
    with tifffile.TiffFile(tile) as tif:
        page = tif.pages[0]
        data = page.asarray().astype(np.float64)
        sx, sy = page.tags["ModelPixelScaleTag"].value[:2]
        tie = page.tags["ModelTiepointTag"].value
        # GeoKey 1025 = 1 means pixel-is-area (tie point is the pixel corner).
        keys = page.tags["GeoKeyDirectoryTag"].value
        area = any(keys[i] == 1025 and keys[i + 3] == 1 for i in range(4, len(keys), 4))
    lon0, lat0 = tie[3] - tie[0] * sx, tie[4] + tie[1] * sy
    shift = 0.5 if area else 0.0
    m_lat, m_lon = metres_per_degree(ORIGIN_LAT)

    # Surface heights on a wider grid so the filters have neighbours at the edge.
    pad = 60.0
    axis = np.arange(-HALF - pad, HALF + pad + 0.1, SPACING)
    east, north = np.meshgrid(axis, axis)
    col = (ORIGIN_LON + east / m_lon - lon0) / sx - shift
    row = (lat0 - (ORIGIN_LAT + north / m_lat)) / sy - shift
    if col.min() < 0 or row.min() < 0 or col.max() >= data.shape[1] - 1 or row.max() >= data.shape[0] - 1:
        raise SystemExit("The area is not fully inside this tile")
    c, r = np.floor(col).astype(int), np.floor(row).astype(int)
    fc, fr = col - c, row - r
    surface = ((data[r, c] * (1 - fc) + data[r, c + 1] * fc) * (1 - fr)
               + (data[r + 1, c] * (1 - fc) + data[r + 1, c + 1] * fc) * fr)

    def filtered(grid, radius, op):
        padded = np.pad(grid, radius, mode="edge")
        width = 2 * radius + 1
        windows = np.lib.stride_tricks.sliding_window_view(padded, (width, width))
        return op(windows, axis=(2, 3))

    ground = filtered(surface, 5, lambda w, axis: np.percentile(w, 20, axis=axis))
    for _ in range(2):
        ground = filtered(ground, 4, np.mean)
    k = int(pad / SPACING)
    ground, surface = ground[k:-k, k:-k], surface[k:-k, k:-k]
    base = float(ground.min())
    size = ground.shape[0]
    result = {
        "source": "Copernicus DEM GLO-30 (surface model), tile N10 E079",
        "attribution": "Produced using Copernicus WorldDEM-30 (c) DLR e.V. 2010-2014 and "
                       "(c) Airbus Defence and Space GmbH 2014-2018 provided under COPERNICUS "
                       "by the European Union and ESA; all rights reserved",
        "classification": "estimated ground: 20th percentile over 110 m, then smoothed",
        "origin_lat": ORIGIN_LAT, "origin_lon": ORIGIN_LON,
        "min_x": -HALF, "min_z": -HALF, "spacing": SPACING, "size": size,
        "base_elevation_m": round(base, 2),
        "heights": [round(float(v) - base, 2) for v in ground.ravel()],
    }
    with open(output, "w", encoding="utf-8") as f:
        json.dump(result, f, separators=(",", ":"))
    print(f"grid {size}x{size}; surface {surface.min():.1f}..{surface.max():.1f} m; "
          f"ground {ground.min():.1f}..{ground.max():.1f} m")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
