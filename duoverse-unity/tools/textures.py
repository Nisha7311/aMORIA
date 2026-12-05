"""Copies the CC0 texture maps the game uses into the project and derives a temple
stone texture (warm granite in coursed blocks) from the ambientCG rock scan.

Usage: python textures.py <ambientcg download folder> <project texture folder>
Needs numpy and imagecodecs.
"""
import os
import shutil
import sys

import imagecodecs
import numpy as np

SETS = {
    "road": "Asphalt012",
    "ground": "Ground054",
    "plaster": "Plaster001",
    "paving": "PavingStones070",
    "concrete": "Concrete034",
    "grass": "Grass004",
    "wood": "Wood026",
}


def read(path):
    with open(path, "rb") as f:
        return imagecodecs.jpeg_decode(f.read()).astype(np.float32) / 255.0


def write(path, image):
    with open(path, "wb") as f:
        f.write(imagecodecs.jpeg_encode((np.clip(image, 0, 1) * 255 + 0.5).astype(np.uint8), level=90))


def temple_stone(rock):
    size = rock.shape[0]
    grey = rock.mean(axis=2)
    grey = (grey - grey.mean()) / (grey.std() + 1e-6)
    random = np.random.default_rng(1010)
    shade = np.ones((size, size), np.float32)
    height = np.ones((size, size), np.float32)
    courses = 6  # the texture covers 2.7 m, so each course is 0.45 m
    course = size // courses
    joint = 4
    for row in range(courses):
        top = row * course
        bottom = size if row == courses - 1 else top + course
        x = int(random.integers(0, size))
        covered = 0
        while covered < size:
            width = int(random.integers(size // 6, size // 3))
            if size - covered - width < size // 8:
                width = size - covered
            columns = np.arange(x + covered, x + covered + width) % size
            shade[top:bottom, columns] = random.uniform(0.95, 1.05)
            height[top:bottom, columns[:joint]] = 0
            shade[top:bottom, columns[:joint]] = 0.74
            covered += width
        height[top:top + joint, :] = 0
        shade[top:top + joint, :] = 0.72
    base = np.array([0.66, 0.53, 0.39], np.float32)
    color = base * (shade * (1 + 0.065 * np.clip(grey, -2.5, 2.5)))[..., None]
    # Bevelled joints and fine grain give the normal map its relief.
    for _ in range(4):
        height = (height + np.roll(height, 1, 0) + np.roll(height, -1, 0)
                  + np.roll(height, 1, 1) + np.roll(height, -1, 1)) / 5
    height = height * 5.0 + 0.35 * np.clip(grey, -2.5, 2.5)
    dx = (np.roll(height, -1, 1) - np.roll(height, 1, 1)) * 0.5
    dy = (np.roll(height, 1, 0) - np.roll(height, -1, 0)) * 0.5  # image rows run downward
    normal = np.dstack([-dx, -dy, np.ones_like(dx)])
    normal /= np.linalg.norm(normal, axis=2, keepdims=True)
    return color, normal * 0.5 + 0.5


def main(source, target):
    os.makedirs(target, exist_ok=True)
    for name, asset in SETS.items():
        folder = os.path.join(source, asset, "x")
        shutil.copyfile(os.path.join(folder, f"{asset}_1K-JPG_Color.jpg"), os.path.join(target, f"{name}_color.jpg"))
        shutil.copyfile(os.path.join(folder, f"{asset}_1K-JPG_NormalGL.jpg"), os.path.join(target, f"{name}_normal.jpg"))
    color, normal = temple_stone(read(os.path.join(source, "Rock030", "x", "Rock030_1K-JPG_Color.jpg"))[..., :3])
    write(os.path.join(target, "stone_color.jpg"), color)
    write(os.path.join(target, "stone_normal.jpg"), normal)
    print("textures written:", len(os.listdir(target)))


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
