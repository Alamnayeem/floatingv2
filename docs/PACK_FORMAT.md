# Character pack format (v1)

A character pack is a ZIP file. It must contain `character.json` at the archive root
(a single wrapper folder is also accepted). Only `.png`, `.gif`, `.json`, `.txt`, `.md`
and `.properties` files are allowed.

## Minimal example

```
my-friend.zip
├── character.json
├── preview.png
└── sheet.png
```

### character.json

```json
{
  "format": 1,
  "id": "my_friend",
  "name": "My Friend",
  "description": "A tiny cloud that follows you around.",
  "version": 1,
  "author": "Your name",
  "preview": "preview.png",
  "premium": false,
  "priceLabel": "Free",
  "movement": { "style": "FLOAT", "speed": 1.0, "size": 140 },
  "animation": {
    "type": "sprite_sheet",
    "sheet": "sheet.png",
    "frameWidth": 256,
    "frameHeight": 256,
    "columns": 8,
    "rows": 1,
    "frames": 8,
    "fps": 12,
    "loop": true
  },
  "customization": { "tintable": true, "outfits": [] }
}
```

### Animation types

| `type` | Required fields | Notes |
| --- | --- | --- |
| `sprite_sheet` | `sheet`, `frameWidth`, `frameHeight`, `columns`, `rows`, `frames`, `fps` | Frames are read left-to-right, top-to-bottom. The PNG must be at least columns×frameWidth wide. |
| `frames` | `frameFiles` (array of PNG paths), `fps` | One transparent PNG per frame, played in order. |
| `gif` | `gif`, `fps` | Decoded with Android's `Movie`, so the GIF's own frame timing plays. |

Max 120 frames. Images must be 8–4096 px per side and no larger than 10 MB each.

### Movement styles

`FLOAT` (gentle drift), `FLUTTER` (lively, changes facing), `ZIGZAG` (bounce up and down),
`CRAWL` (walks along the bottom edge), `HOVER` (stays near a home point).
`speed` is 0.2–3.0, `size` is 56–260 dp.

## Validation and safety

The installer rejects:

- absolute paths, `..` traversal, backslashes, NUL bytes, symlinks
- ZIPs with more than 256 entries, more than 60 MB unpacked, or any file over 10 MB
- duplicate names inside the archive
- non-image files pretending to be images (magic-byte check)
- images whose declared size does not fit the frame grid
- ids that collide with a built-in friend

Packs are extracted into a private staging folder, shown in a preview dialog, and only
moved to `files/characters/<id>/` when you press **Install**. Deleting a friend removes
that folder; bundled characters can never be deleted.

## Making a pack

Use `tools/make-pack.sh <folder>` (or zip the folder yourself). Frames must have
transparent backgrounds; a 256×256 canvas with the character centred looks best.
