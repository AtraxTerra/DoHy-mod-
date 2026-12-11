#!/usr/bin/env python3
"""Le pack de la galerie du clicker : des images et des videos en cartes a collectionner.

Minecraft ne lit ni JPEG ni video. Ce script prepare chaque fichier :

- une image donne l'image entiere en PNG (1280 pixels au plus sur le grand cote), sa
  vignette recadree en 3 x 4 (150 x 200) et une mosaique de 6 x 8 pixels, montree tant que
  la carte n'est pas trouvee ;
- une video donne ses images en JPEG, 20 par seconde, 640 pixels de large au plus,
  rangees dans un fichier .dvid que le mod lit image par image, son son en Ogg Vorbis
  (declare dans sounds.json), et une image de garde (vignette, mosaique) ;
- un GIF anime devient une video sans son (le mod la lit en boucle) : ses images sont
  posees sur un fond sombre (la transparence), au rythme de leurs propres durees.

Le tout part dans un pack de ressources (.zip) a poser dans le dossier dohy_galerie du jeu,
ou le mod le charge tout seul. Les lignes des cartes, elles, vont dans
config/dohy/galerie.json du serveur (cle "cards") : le script les ecrit a cote du pack.

Les fichiers de la galerie ne vont JAMAIS dans le depot (il est public) : seulement ce
script. Il demande Pillow, et ffmpeg et ffprobe pour les videos.

Usage :
    python3 tools/galerie.py auto DOSSIER/ SORTIE/ [--nom galerie-x] [--prefixe x] [--titre T]
        toutes les images du dossier, chacune a une rarete tiree au hasard (Commune, Rare,
        Epique), et les GIF animes en videos Legendaires ; titres numerotes. N'affiche aucun
        nom de fichier : le dossier peut etre personnel.
    python3 tools/galerie.py pack LISTE.json SOURCES/ SORTIE/
        LISTE.json : {"pack": "galerie-1", "cards": [{"id": "sakura", "title": "Sakura",
                      "rarity": "rare", "file": "sakura.jpg"}, ...]}
        ecrit SORTIE/galerie-1.zip et SORTIE/galerie-1.cards.json
    python3 tools/galerie.py exemple DOSSIER/
        fabrique des images et une video d'essai, et leur LISTE.json (pour la CI)
"""
import argparse
import bisect
import io
import json
import pathlib
import re
import shutil
import struct
import subprocess
import sys
import random
import tempfile
import zipfile

from PIL import Image, ImageDraw, ImageOps, ImageSequence

ID = re.compile(r"[a-z0-9_]{1,40}$")
FULL_MAX = 1280
THUMB = (150, 200)
TEASER = (6, 8)
VIDEO_FPS = 20
VIDEO_WIDTH = 640
VIDEO_QUALITY = 5
VIDEO_EXTENSIONS = {".mp4", ".webm", ".mov", ".mkv", ".avi", ".m4v"}
IMAGE_EXTENSIONS = {".jpg", ".jpeg", ".png", ".webp", ".bmp"}
# Le fond de la visionneuse : sous la transparence d'un PNG ou d'un GIF.
BACKGROUND = (10, 10, 13)
# Le format des packs de ressources de Minecraft 26.2 (version.json : resource 88).
PACK_FORMAT = {"min_format": [88, 0], "max_format": [99, 0]}
BLUR = json.dumps({"texture": {"blur": True, "clamp": True}}, indent=2) + "\n"


def png(image):
    buffer = io.BytesIO()
    image.save(buffer, format="PNG")
    return buffer.getvalue()


def cover(image, size):
    """Recadre au centre a la proportion de size, puis reduit (comme object-fit: cover)."""
    return ImageOps.fit(image, size, method=Image.LANCZOS, centering=(0.5, 0.4))


def flatten(image):
    """Une image en RVB, sa transparence posee sur le fond de la visionneuse."""
    if image.mode in ("RGBA", "LA", "P", "PA") or "transparency" in image.info:
        rgba = image.convert("RGBA")
        back = Image.new("RGBA", rgba.size, BACKGROUND + (255,))
        back.alpha_composite(rgba)
        return back.convert("RGB")
    return image.convert("RGB")


def still(image):
    """L'image entiere, la vignette et la mosaique d'une image (ou de l'image de garde d'une video)."""
    image = flatten(ImageOps.exif_transpose(image))
    full = image.copy()
    full.thumbnail((FULL_MAX, FULL_MAX), Image.LANCZOS)
    thumb = cover(image, THUMB)
    teaser = cover(image, (TEASER[0] * 20, TEASER[1] * 20)).resize(TEASER, Image.BOX)
    return full, thumb, teaser


def run(command):
    result = subprocess.run(command, capture_output=True, text=True)
    if result.returncode != 0:
        raise SystemExit("echec de %s :\n%s" % (command[0], result.stderr[-2000:]))
    return result.stdout


def probe(path):
    """Dimensions, duree et presence d'un son, par ffprobe."""
    data = json.loads(run(["ffprobe", "-v", "error", "-show_streams", "-show_format", "-of", "json", str(path)]))
    video = next((s for s in data.get("streams", []) if s.get("codec_type") == "video"), None)
    if video is None:
        raise SystemExit("%s : pas de piste video" % path)
    audio = any(s.get("codec_type") == "audio" for s in data.get("streams", []))
    duration = float(data.get("format", {}).get("duration") or video.get("duration") or 0.0)
    return int(video["width"]), int(video["height"]), duration, audio


def video(path, work):
    """Les images d'une video en JPEG, son son en Ogg, son image de garde."""
    width, height, duration, audio = probe(path)
    frames = work / "frames"
    frames.mkdir(parents=True, exist_ok=True)
    scale = "scale='min(%d,iw)':-2:flags=lanczos" % VIDEO_WIDTH
    run(["ffmpeg", "-v", "error", "-y", "-i", str(path), "-vf", "fps=%d,%s" % (VIDEO_FPS, scale),
         "-q:v", str(VIDEO_QUALITY), "-pix_fmt", "yuvj420p", str(frames / "%06d.jpg")])
    files = sorted(frames.glob("*.jpg"))
    if not files:
        raise SystemExit("%s : aucune image extraite" % path)
    blobs = [f.read_bytes() for f in files]
    first = Image.open(files[0])
    frame_w, frame_h = first.size
    for f in files:
        with Image.open(f) as check:
            if check.size != (frame_w, frame_h):
                raise SystemExit("%s : images de tailles differentes" % path)
    clip = container(blobs, frame_w, frame_h)
    sound = None
    if audio:
        ogg = work / "son.ogg"
        run(["ffmpeg", "-v", "error", "-y", "-i", str(path), "-vn", "-ac", "2", "-ar", "44100",
             "-c:a", "libvorbis", "-q:a", "4", str(ogg)])
        sound = ogg.read_bytes()
    # L'image de garde : a 10 % de la video, la ou elle a commence.
    poster = Image.open(files[min(len(files) - 1, len(files) // 10)]).convert("RGB")
    seconds = round(len(blobs) / VIDEO_FPS, 2)
    return clip, sound, poster, frame_w, frame_h, seconds


def container(blobs, width, height):
    """Le fichier .dvid : en-tete, positions des images, images JPEG bout a bout."""
    offsets = [0]
    for blob in blobs:
        offsets.append(offsets[-1] + len(blob))
    header = b"DOHYVID1" + struct.pack(">IIII", width, height, VIDEO_FPS * 1000, len(blobs))
    header += struct.pack(">%dI" % len(offsets), *offsets)
    return header + b"".join(blobs)


def animated(path):
    """Un GIF anime : ses images posees sur le fond, reechantillonnees a 20 par seconde."""
    frames = []
    starts = []
    clock = 0
    with Image.open(path) as source:
        for frame in ImageSequence.Iterator(source):
            delay = frame.info.get("duration") or 100
            # Comme les navigateurs : une duree de moins de 20 ms vaut 100 ms.
            delay = delay if delay >= 20 else 100
            frames.append(flatten(frame))
            starts.append(clock)
            clock += delay
    total = max(clock, 1)
    count = max(1, round(total * VIDEO_FPS / 1000.0))
    width, height = frames[0].size
    if width > VIDEO_WIDTH:
        height = round(height * VIDEO_WIDTH / width)
        width = VIDEO_WIDTH
    width -= width % 2
    height = max(2, height - height % 2)
    blobs = []
    for index in range(count):
        at = index * 1000.0 / VIDEO_FPS
        frame = frames[max(0, bisect.bisect_right(starts, at) - 1)]
        if frame.size != (width, height):
            frame = frame.resize((width, height), Image.LANCZOS)
        buffer = io.BytesIO()
        frame.save(buffer, format="JPEG", quality=85)
        blobs.append(buffer.getvalue())
    poster = frames[min(len(frames) - 1, len(frames) // 10)]
    return container(blobs, width, height), poster, width, height, round(count / VIDEO_FPS, 2)


def is_animated(path):
    with Image.open(path) as image:
        return getattr(image, "is_animated", False) and getattr(image, "n_frames", 1) > 1


def build(listing, sources, out, discreet=False):
    spec = json.loads(pathlib.Path(listing).read_text(encoding="utf-8")) if not isinstance(listing, dict) \
        else listing
    name = spec.get("pack", "galerie")
    if not re.fullmatch(r"[A-Za-z0-9_.-]{1,60}", name):
        raise SystemExit("nom de pack invalide : %r" % name)
    sources = pathlib.Path(sources)
    out = pathlib.Path(out)
    out.mkdir(parents=True, exist_ok=True)
    cards = []
    sounds = {}
    files = {}
    seen = set()
    for card in spec["cards"]:
        cid = card["id"]
        if not ID.match(cid) or cid in seen:
            raise SystemExit("identifiant invalide ou en double : %r (a-z, 0-9, _)" % cid)
        seen.add(cid)
        source = sources / card["file"]
        if not source.exists():
            raise SystemExit("fichier absent : %s" % source)
        base = "assets/dohy/textures/galerie/" + cid
        entry = {"id": cid, "title": card.get("title", cid), "rarity": card.get("rarity", "common")}
        if source.suffix.lower() == ".gif" and is_animated(source):
            clip, poster, width, height, seconds = animated(source)
            files["assets/dohy/galerie/%s.dvid" % cid] = clip
            full, thumb, teaser = still(poster)
            entry.update({"kind": "video", "width": width, "height": height, "seconds": seconds,
                          "sound": False})
        elif source.suffix.lower() in VIDEO_EXTENSIONS:
            with tempfile.TemporaryDirectory() as tmp:
                clip, sound, poster, width, height, seconds = video(source, pathlib.Path(tmp))
            files["assets/dohy/galerie/%s.dvid" % cid] = clip
            if sound is not None:
                files["assets/dohy/sounds/galerie/%s.ogg" % cid] = sound
                sounds["galerie." + cid] = {"sounds": [{"name": "dohy:galerie/" + cid, "stream": True}]}
            full, thumb, teaser = still(poster)
            entry.update({"kind": "video", "width": width, "height": height, "seconds": seconds,
                          "sound": sound is not None})
        else:
            with Image.open(source) as image:
                full, thumb, teaser = still(image)
            entry.update({"kind": "image", "width": full.width, "height": full.height})
        files[base + ".png"] = png(full)
        files[base + ".png.mcmeta"] = BLUR.encode()
        files[base + "_mini.png"] = png(thumb)
        files[base + "_mini.png.mcmeta"] = BLUR.encode()
        files[base + "_flou.png"] = png(teaser)
        cards.append(entry)
        if discreet:
            print("carte %-24s %-6s %-10s %dx%d" % (cid, entry["kind"], entry["rarity"], entry["width"],
                                                   entry["height"]))
        else:
            print("carte %-24s %-6s %s" % (cid, entry["kind"], source.name))
    meta = {"pack": dict({"description": "Galerie Berskar : %d cartes" % len(cards)}, **PACK_FORMAT)}
    files["pack.mcmeta"] = (json.dumps(meta, indent=2) + "\n").encode()
    if sounds:
        files["assets/dohy/sounds.json"] = (json.dumps(sounds, indent=2) + "\n").encode()
    if cards:
        icon = Image.open(io.BytesIO(files["assets/dohy/textures/galerie/%s_mini.png" % cards[0]["id"]]))
        files["pack.png"] = png(ImageOps.fit(icon, (128, 128), method=Image.LANCZOS))
    target = out / (name + ".zip")
    with zipfile.ZipFile(target, "w") as archive:
        for path in sorted(files):
            info = zipfile.ZipInfo(path, date_time=(2026, 1, 1, 0, 0, 0))
            compressed = path.endswith((".json", ".mcmeta"))
            info.compress_type = zipfile.ZIP_DEFLATED if compressed else zipfile.ZIP_STORED
            archive.writestr(info, files[path])
    lines = out / (name + ".cards.json")
    lines.write_text(json.dumps(cards, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print("pack : %s (%.1f Mo), cartes : %s" % (target, target.stat().st_size / 1e6, lines))


def auto(folder, out, name, prefix, title, gif_title):
    """Tout un dossier : les images a une rarete tiree au hasard, les GIF animes en Legendaires.

    Aucun nom de fichier n'est affiche ni ecrit : les titres sont numerotes, et les cartes
    ne gardent que leur identifiant, leur titre, leur rarete et leurs dimensions.
    """
    folder = pathlib.Path(folder)
    if not re.fullmatch(r"[a-z0-9_]{1,24}", prefix):
        raise SystemExit("prefixe invalide : %r (a-z, 0-9, _)" % prefix)
    entries = sorted(p for p in folder.iterdir() if p.is_file())
    stills = [p for p in entries if p.suffix.lower() in IMAGE_EXTENSIONS]
    # Les GIF sont Legendaires : animes, ils deviennent des videos ; fixes, des images.
    moving = [p for p in entries if (p.suffix.lower() == ".gif" and is_animated(p))
              or p.suffix.lower() in VIDEO_EXTENSIONS]
    fixed = [p for p in entries if p.suffix.lower() == ".gif" and not is_animated(p)]
    chance = random.SystemRandom()
    chance.shuffle(stills)
    chance.shuffle(moving)
    # Les images : environ 45 % de communes, 35 % de rares, le reste epique.
    commons = round(len(stills) * 0.45)
    rares = round(len(stills) * 0.35)
    rarities = ["common"] * commons + ["rare"] * rares + ["epic"] * (len(stills) - commons - rares)
    chance.shuffle(rarities)
    cards = []
    for index, path in enumerate(stills, 1):
        cards.append({"id": "%s_%02d" % (prefix, index), "title": "%s %d" % (title, index),
                      "rarity": rarities[index - 1], "file": path.name})
    for index, path in enumerate(moving + fixed, 1):
        cards.append({"id": "%s_gif_%d" % (prefix, index), "title": "%s %d" % (gif_title, index),
                      "rarity": "legendary", "file": path.name})
    skipped = len(entries) - len(stills) - len(moving) - len(fixed)
    print("dossier : %d images, %d animations, %d GIF fixes, %d fichiers ignores" % (len(stills), len(moving),
                                                                                    len(fixed), skipped))
    build({"pack": name, "cards": cards}, folder, out, discreet=True)


def example(folder):
    """Des images et une video d'essai, dessinees ici : de quoi verifier la galerie en jeu."""
    folder = pathlib.Path(folder)
    folder.mkdir(parents=True, exist_ok=True)
    palette = [((236, 72, 153), (59, 7, 100)), ((56, 189, 248), (30, 27, 75)), ((250, 204, 21), (124, 45, 18)),
               ((52, 211, 153), (6, 78, 59)), ((248, 113, 113), (69, 10, 10)), ((167, 139, 250), (30, 41, 59))]
    rarities = ["common", "common", "rare", "rare", "epic", "legendary"]
    cards = []
    for index, (top, bottom) in enumerate(palette):
        width, height = (900, 1200) if index % 2 == 0 else (1600, 900)
        image = Image.new("RGB", (width, height))
        draw = ImageDraw.Draw(image)
        for y in range(height):
            t = y / (height - 1)
            draw.line([(0, y), (width, y)], fill=tuple(int(a + (b - a) * t) for a, b in zip(top, bottom)))
        for ring in range(6):
            r = int(min(width, height) * (0.12 + ring * 0.07))
            draw.ellipse([width / 2 - r, height * 0.42 - r, width / 2 + r, height * 0.42 + r],
                         outline=(255, 255, 255), width=max(2, width // 300))
        draw.rectangle([width * 0.1, height * 0.78, width * 0.9, height * 0.9], fill=(15, 15, 20))
        draw.text((width * 0.14, height * 0.81), "EXEMPLE %d" % (index + 1), fill=(255, 255, 255),
                  font_size=max(24, width // 14))
        name = "exemple_%d.png" % (index + 1)
        image.save(folder / name)
        cards.append({"id": "exemple_%d" % (index + 1), "title": "Exemple %d" % (index + 1),
                      "rarity": rarities[index], "file": name})
    run(["ffmpeg", "-v", "error", "-y", "-f", "lavfi", "-i", "testsrc2=size=1280x720:rate=30:duration=4",
         "-f", "lavfi", "-i", "sine=frequency=440:duration=4", "-shortest", "-c:v", "libx264",
         "-pix_fmt", "yuv420p", "-c:a", "aac", str(folder / "video_essai.mp4")])
    cards.append({"id": "video_essai", "title": "Video d'essai", "rarity": "legendary", "file": "video_essai.mp4"})
    # Un GIF anime a fond transparent : une balle qui rebondit, douze images de 80 ms.
    balls = []
    for step in range(12):
        frame = Image.new("RGBA", (320, 240), (0, 0, 0, 0))
        draw = ImageDraw.Draw(frame)
        y = 40 + abs(6 - step) * 22
        draw.ellipse([130, y, 190, y + 60], fill=(250, 204, 21, 255))
        draw.rectangle([0, 220, 320, 240], fill=(52, 211, 153, 255))
        balls.append(frame)
    balls[0].save(folder / "gif_essai.gif", save_all=True, append_images=balls[1:], duration=80, loop=0,
                  disposal=2, transparency=0)
    cards.append({"id": "gif_essai", "title": "GIF d'essai", "rarity": "legendary", "file": "gif_essai.gif"})
    (folder / "liste.json").write_text(json.dumps({"pack": "galerie-essai", "cards": cards}, indent=2) + "\n",
                                       encoding="utf-8")
    print("exemple : %d cartes dans %s" % (len(cards), folder))


def main():
    parser = argparse.ArgumentParser()
    sub = parser.add_subparsers(dest="command", required=True)
    pack = sub.add_parser("pack")
    pack.add_argument("liste")
    pack.add_argument("sources")
    pack.add_argument("sortie")
    sample = sub.add_parser("exemple")
    sample.add_argument("dossier")
    whole = sub.add_parser("auto")
    whole.add_argument("dossier")
    whole.add_argument("sortie")
    whole.add_argument("--nom", default="galerie")
    whole.add_argument("--prefixe", default="carte")
    whole.add_argument("--titre", default="Image")
    whole.add_argument("--titre-gif", default="GIF")
    args = parser.parse_args()
    for tool in ("ffmpeg", "ffprobe"):
        if shutil.which(tool) is None:
            print("attention : %s introuvable, les videos ne passeront pas" % tool, file=sys.stderr)
    if args.command == "pack":
        build(args.liste, args.sources, args.sortie)
    elif args.command == "auto":
        auto(args.dossier, args.sortie, args.nom, args.prefixe, args.titre, args.titre_gif)
    else:
        example(args.dossier)


if __name__ == "__main__":
    main()
