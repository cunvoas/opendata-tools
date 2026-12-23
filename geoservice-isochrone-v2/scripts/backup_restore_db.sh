#!/usr/bin/env bash
# Backup/Restore PostgreSQL database - one gzipped SQL file per table
# Usage:
#   ./backup_restore_db.sh backup   -d DB -h HOST -p PORT -U USER [-o OUTDIR] [--opendata]
#   ./backup_restore_db.sh restore  -d DB -h HOST -p PORT -U USER [-o OUTDIR] [-b BATCH] [--opendata]
#   ./backup_restore_db.sh list     -d DB -h HOST -p PORT -U USER [--opendata]
#
# --opendata : inclut les grosses tables de données sources (filosofi, iris, cadastre, etc.)
#
# Env vars: PGPASSWORD (optional)

# pipefail : un échec dans un pipe (ex. gunzip -> psql) fait échouer le script,
# au lieu de renvoyer uniquement le code de la dernière commande.
set -e
set -o pipefail
umask 077

# ─── Defaults ───────────────────────────────────────────────────────────────
DB=""
HOST="localhost"
PORT="5432"
USER="postgres"
OUTDIR="./${DB}/$(date +%Y%m%d)"
BATCH=1000
OPENDATA=false

# ─── Topological order for restore (parents before children) ──────────────
# Tables référencées par schema.table ; les identifiants sensibles à la casse
# sont entre guillemets (ex. public."iris_data_D2020").
# OPENDATA : tables de données sources, sans dépendance FK.
TABLES_OPENDATA='
  public.cadastre
  public.laposte
  public.insee_densite_city
  public.filosofi_200m_2015
  public.filosofi_200m_2017
  public.filosofi_200m_2019
  public.filosofi_200m_2021
  public.iris_data
  public.iris_data_2020
  public.iris_shape
  public.lille_parcs_jardins
  public.park_overpass
  public.carre200onlyshape
  public.ign_topo_vegetal
'

# Level 0: no FK dependencies
TABLES_L0='
  public.adm_region
  public.park_type
  public.adm_asso
  public.park_proposal_meta
  public.dashboard
  public.dashboard_cache
  public.parc_photo
  public.cadastre_proche
  public.compute_job
  public.compute_iris_job
  public.adm_activity_stats
  public.adm_contrib_action
  public.park_area_computed
  public.iris_data_computed
  public.carre200_computed_v2
  public.project_simul
  public.project_simul_isochrone
  public.project_simul_work
  public.park_proposal_work
  public.manual_park_proposal_meta
  public.manual_park_proposal
  public.manual_eval_work
  public.ndvi_api_quota
  public.geography_columns
  public.geometry_columns
  public.spatial_ref_sys
  bati.bati_staging_bdnb
  bati.bati_building
  bati.bati_job
  bati.bati_osm_zone
  bati.flyway_schema_history
  lidar.lidar_job
  lidar.lidar_result
  lidar.flyway_schema_history
'

# Level 1: FK to Level 0
TABLES_L1='
  public.adm_com2commune
  public.adm_departement
  public.park_area
  public.adm_contrib
'

# Level 2: FK to Level 0-1
TABLES_L2='
  public.city
  public.auth_refresh_token
'

# Level 3: FK to Level 0-2
TABLES_L3='
  public.parc_jardin
  public.park_entrance
  public.park_proposal
  public.ndvi_job
  public.ndvi_observation
  public.vegetation_job
'

# Level 4: FK to Level 0-3
TABLES_L4='
  public.parc_prefecture
  public.ndvi_result
  public.vegetation_results
'

TABLES_CORE="${TABLES_L0} ${TABLES_L1} ${TABLES_L2} ${TABLES_L3} ${TABLES_L4}"

# ─── Parse args ────────────────────────────────────────────────────────────
MODE=""
while [ $# -gt 0 ]; do
  case "$1" in
    backup|restore|list) MODE="$1"; shift ;;
    -d) DB="$2"; shift 2 ;;
    -h) HOST="$2"; shift 2 ;;
    -p) PORT="$2"; shift 2 ;;
    -U) USER="$2"; shift 2 ;;
    -s) SCHEMA="$2"; shift 2 ;;
    -o) OUTDIR="$2"; shift 2 ;;
    -b) BATCH="$2"; shift 2 ;;
    --opendata) OPENDATA=true; shift ;;
    *)  echo "Usage: $0 {backup|restore|list} -d DB -h HOST -p PORT -U USER [-o OUTDIR] [-b BATCH] [--opendata]"; exit 1 ;;
  esac
done

[ -z "$DB" ] && { echo "ERROR: -d DB required"; exit 1; }
[ -z "$MODE" ] && { echo "ERROR: specify backup|restore|list"; exit 1; }

PG_OPTS="-h $HOST -p $PORT -U $USER -d $DB"

if [ "$OPENDATA" = true ]; then
  RESTORE_ORDER="${TABLES_OPENDATA} ${TABLES_CORE}"
else
  RESTORE_ORDER="${TABLES_CORE}"
fi

# Schemas présents dans la liste (public, bati, lidar).
SCHEMAS=$(printf '%s\n' $RESTORE_ORDER | sed 's/\..*//' | sort -u | tr '\n' ' ')

table_file_name() {
  printf '%s' "$1" | tr -d '"'
}

# ─── List tables in topological order ──────────────────────────────────────
list_tables() {
  echo "=== Tables in topological order (restore sequence) ==="
  i=0
  for tbl in $RESTORE_ORDER; do
    i=$((i + 1))
    echo "  [$i] $tbl"
  done
  echo ""
  echo "Total: $i tables"
}

# ─── Backup: one file per table, gzipped ───────────────────────────────────
do_backup() {
  mkdir -p "$OUTDIR"
  echo "Backup → $OUTDIR/"

  for tbl in $RESTORE_ORDER; do
    base_name=$(table_file_name "$tbl")
    outfile="$OUTDIR/${base_name}.sql"

    echo "  Exporting: $tbl ..."
    pg_dump $PG_OPTS \
      --table="$tbl" \
      --data-only \
      --column-inserts \
      --rows-per-insert="${BATCH}" \
      --on-conflict-do-nothing \
      --no-owner \
      --no-acl \
      --no-comments  > "$outfile"

    gzip -f "$outfile"
    echo "    → ${outfile}.gz ($(stat -c%s "${outfile}.gz" 2>/dev/null || stat -f%z "${outfile}.gz" 2>/dev/null) bytes)"
  done

  # Export schema (structure only) for full restore
  echo "  Exporting schema ..."
  schema_args=""
  for schema in $SCHEMAS; do
    schema_args="$schema_args --schema=$schema"
  done
  # shellcheck disable=SC2086
  pg_dump $PG_OPTS \
    $schema_args \
    --schema-only \
    --no-owner \
    --no-acl > "$OUTDIR/00_schema.sql"
  gzip -f "$OUTDIR/00_schema.sql"
  echo "  Done: $(ls -1 ${OUTDIR}/*.sql.gz 2>/dev/null | wc -l) files"
}

# ─── Restore: schema first, then data in topological order ─────────────────
do_restore() {
  echo "Restore from $OUTDIR/"

  # Restore schema
  schema_file="$OUTDIR/00_schema.sql.gz"
  if [ -f "$schema_file" ]; then
    echo "  Restoring schema ..."
    # PostGIS est nécessaire pour les colonnes geometry/geography.
    if [ "$(psql $PG_OPTS -tA -c "SELECT count(*) FROM pg_extension WHERE extname='postgis'")" = "0" ]; then
      echo "  Creating extension postgis ..."
      psql $PG_OPTS -v ON_ERROR_STOP=1 -q -c "CREATE EXTENSION postgis;"
    fi
    # Les schémas sont créés ici puis les CREATE SCHEMA du dump sont retirés.
    for schema in $SCHEMAS; do
      psql $PG_OPTS -v ON_ERROR_STOP=1 -q -c "CREATE SCHEMA IF NOT EXISTS $schema;"
    done
    gunzip -c "$schema_file" \
      | grep -vE "^CREATE SCHEMA (public|bati|lidar);$" \
      | psql $PG_OPTS -v ON_ERROR_STOP=1
  else
    echo "  WARNING: $schema_file not found, skipping schema restore"
  fi

  # Restore data in topological order
  echo "  Restoring data (FK order) ..."
  for tbl in $RESTORE_ORDER; do
    base_name=$(table_file_name "$tbl")
    datafile="$OUTDIR/${base_name}.sql.gz"
    if [ -f "$datafile" ]; then
      echo "  Importing: $tbl ..."
      gunzip -c "$datafile" | psql $PG_OPTS -v ON_ERROR_STOP=1
    else
      echo "  SKIP: $tbl (file not found)"
    fi
  done
  echo "  Restore complete"
}

# ─── Main ──────────────────────────────────────────────────────────────────
case "$MODE" in
  list)    list_tables ;;
  backup)  do_backup ;;
  restore) do_restore ;;
esac
