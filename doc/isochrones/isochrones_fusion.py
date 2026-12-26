# Script de génération de GIF
# requière:
# pip install osmnx networkx geopandas shapely contextily matplotlib pillow


import io
import matplotlib.pyplot as plt
from matplotlib.patches import Polygon as MplPolygon
from shapely.geometry import LineString, Point, Polygon
from shapely.ops import unary_union
from PIL import Image

# 1. Polygone de la zone verte (coordonnées locales en mètres)
zone_verte = Polygon([
    (-420, -240), (-120, -340), (260, -280), (450, -40),
    (360, 260), (40, 350), (-290, 270), (-470, 60),
])

# 2. Trois routes d'entrée distinctes arrivant de l'extérieur jusqu'à la bordure
entrees = [
    {
        "nom": "Entrée 1",
        "couleur": "#e63946",
        "route": LineString([(-920, 420), (-670, 250), (-445, 115)]),
    },
    {
        "nom": "Entrée 2",
        "couleur": "#2a9d8f",
        "route": LineString([(920, 320), (650, 220), (392, 152)]),
    },
    {
        "nom": "Entrée 3",
        "couleur": "#457b9d",
        "route": LineString([(-80, -820), (-30, -560), (12, -319)]),
    },
]

# Le point d'entrée correspond à l'extrémité de chaque route sur le bord de la zone verte
for e in entrees:
    x_fin, y_fin = e["route"].coords[-1]
    e["point"] = Point(x_fin, y_fin)

rayon_max = 320  # portée finale de chaque isochrone (en mètres)
paliers = [65, 130, 195, 260, 320]

def isochrone_organique(pt, rayon):
    """Crée un isochrone légèrement lobé autour d'une entrée."""
    formes = [
        pt.buffer(rayon, resolution=48),
        Point(pt.x + rayon * 0.16, pt.y + rayon * 0.08).buffer(rayon * 0.78, resolution=48),
        Point(pt.x - rayon * 0.12, pt.y - rayon * 0.14).buffer(rayon * 0.72, resolution=48),
    ]
    return unary_union(formes)

isochrones_finaux = [isochrone_organique(e["point"], rayon_max) for e in entrees]
fusion_finale = unary_union(isochrones_finaux)

def tracer_shapely(ax, geom, **kwargs):
    if geom.geom_type == "Polygon":
        ax.add_patch(MplPolygon(list(geom.exterior.coords), closed=True, **kwargs))
    elif geom.geom_type == "MultiPolygon":
        for poly in geom.geoms:
            ax.add_patch(MplPolygon(list(poly.exterior.coords), closed=True, **kwargs))

def rendre_image(polys_actifs, nb_entrees_visibles, afficher_fusion=False, titre=""):
    fig, ax = plt.subplots(figsize=(7, 6.2), dpi=110)
    ax.set_facecolor("#f4f3ee")
    ax.set_xlim(-950, 950)
    ax.set_ylim(-850, 620)
    ax.set_aspect("equal")

    # Zone verte centrale
    tracer_shapely(
        ax, zone_verte,
        facecolor="#74c69d", edgecolor="#2d6a4f", linewidth=2.5, alpha=0.85, zorder=2
    )
    ax.text(0, 15, "Zone verte", ha="center", va="center",
            fontsize=11, fontweight="bold", color="#1b4332", zorder=3)

    # 3 routes d'entrée distinctes menant à la zone verte
    for e in entrees:
        rx, ry = e["route"].xy
        ax.plot(rx, ry, color="#495057", linewidth=7, solid_capstyle="round", zorder=3)
        ax.plot(rx, ry, color="#f8f9fa", linewidth=1.3, linestyle=(0, (5, 5)), zorder=4)

    # Isochrones individuels ou fusion finale
    if afficher_fusion:
        tracer_shapely(
            ax, fusion_finale,
            facecolor="#6a4c93", edgecolor="#3c2659", linewidth=2.5, alpha=0.45, zorder=5
        )
    else:
        for poly, couleur in polys_actifs:
            tracer_shapely(
                ax, poly,
                facecolor=couleur, edgecolor=couleur, linewidth=2, alpha=0.35, zorder=5
            )

    # Marqueurs et étiquettes des entrées
    for i in range(nb_entrees_visibles):
        e = entrees[i]
        ax.scatter(e["point"].x, e["point"].y, s=120, color=e["couleur"],
                   edgecolor="white", linewidth=2, zorder=6)
        ax.annotate(
            e["nom"],
            (e["point"].x, e["point"].y),
            xytext=(0, 11),
            textcoords="offset points",
            ha="center",
            fontsize=8.5,
            fontweight="bold",
            color="#1d1d2c",
            bbox=dict(boxstyle="round,pad=0.2", fc="white", ec="none", alpha=0.9),
            zorder=7,
        )

    ax.set_title(titre, fontsize=12, fontweight="bold", pad=10)
    ax.set_xticks([])
    ax.set_yticks([])
    plt.tight_layout(pad=0.3)

    buf = io.BytesIO()
    fig.savefig(buf, format="png")
    plt.close(fig)
    buf.seek(0)
    return Image.open(buf).convert("P", palette=Image.ADAPTIVE)

# 3. Assemblage du GIF
frames = []
durees = []
polys_fixes = []

for idx, e in enumerate(entrees):
    frames.append(rendre_image(polys_fixes, idx + 1, titre=e["nom"]))
    durees.append(550)

    for r in paliers:
        poly = isochrone_organique(e["point"], r)
        frames.append(
            rendre_image(
                polys_fixes + [(poly, e["couleur"])],
                idx + 1,
                titre=f"{e['nom']} — isochrone {r} m",
            )
        )
        durees.append(220)

    polys_fixes.append((isochrones_finaux[idx], e["couleur"]))

frames.append(
    rendre_image([], len(entrees), afficher_fusion=True,
                 titre="Fusion des 3 isochrones d'entrée")
)
durees.append(2200)

frames[0].save(
    "isochrones_zone_verte.gif",
    save_all=True,
    append_images=frames[1:],
    duration=durees,
    loop=0,
    optimize=True,
)
print("GIF généré : isochrones_zone_verte.gif")
