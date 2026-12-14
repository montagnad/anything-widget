#!/usr/bin/env bash
# Envia o widget.json para o celular Android e manda o widget recarregar.
#
# Uso:
#   ./scripts/push-widget.sh [arquivo.json]
#   ./scripts/push-widget.sh --serial 192.168.0.10:5555
#   ./scripts/push-widget.sh --widget-id 129 --profile lancamento
#
# Requer: adb no PATH, celular com depuração USB/sem fio ativa e o app
# Anything Widget instalado (com pelo menos um widget na tela inicial).
set -euo pipefail

PACKAGE="com.montagnad.anythingwidget"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
CONFIG="$SCRIPT_DIR/../widget.json"
SERIAL=""
WIDGET_ID=""
PROFILE=""

usage() {
  sed -n '2,11p' "$0" | sed 's/^# \{0,1\}//'
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --serial) SERIAL="${2:-}"; shift 2 ;;
    --widget-id) WIDGET_ID="${2:-}"; shift 2 ;;
    --profile) PROFILE="${2:-}"; shift 2 ;;
    -h|--help) usage; exit 0 ;;
    -*) echo "Opção desconhecida: $1" >&2; usage >&2; exit 1 ;;
    *) CONFIG="$1"; shift ;;
  esac
done

if [[ (-n "$WIDGET_ID" && -z "$PROFILE") || (-z "$WIDGET_ID" && -n "$PROFILE") ]]; then
  echo "Use --widget-id e --profile juntos para vincular um widget a um perfil." >&2
  exit 1
fi

command -v adb >/dev/null 2>&1 || { echo "adb não encontrado no PATH. Instale o Android platform-tools." >&2; exit 1; }
[[ -f "$CONFIG" ]] || { echo "Arquivo não encontrado: $CONFIG" >&2; exit 1; }

# Valida a sintaxe do JSON antes de enviar (se houver node ou python3).
if command -v node >/dev/null 2>&1; then
  node -e 'JSON.parse(require("fs").readFileSync(process.argv[1], "utf8"))' "$CONFIG" \
    || { echo "JSON inválido em $CONFIG" >&2; exit 1; }
elif command -v python3 >/dev/null 2>&1; then
  python3 -c 'import json,sys; json.load(open(sys.argv[1], encoding="utf-8"))' "$CONFIG" \
    || { echo "JSON inválido em $CONFIG" >&2; exit 1; }
fi

# Lista aparelhos prontos (estado "device"); entradas mdns (_adb-tls-connect._tcp)
# costumam ser o mesmo aparelho visto por outro transporte, então têm prioridade menor.
mapfile -t READY < <(adb devices | tail -n +2 | awk -F '\t' 'NF>=2 && $2 ~ /^device/ {print $1}')
PREFERRED=()
for s in "${READY[@]:-}"; do
  [[ -z "$s" ]] && continue
  [[ "$s" == *._adb-tls-connect._tcp ]] && continue
  PREFERRED+=("$s")
done

if [[ -n "$SERIAL" ]]; then
  found=0
  for s in "${READY[@]:-}"; do [[ "$s" == "$SERIAL" ]] && found=1; done
  if [[ $found -eq 0 ]]; then
    echo "Dispositivo '$SERIAL' não está pronto no adb. Veja 'adb devices'." >&2
    exit 1
  fi
  TARGET="$SERIAL"
else
  if [[ ${#PREFERRED[@]} -eq 0 && ${#READY[@]} -eq 0 ]]; then
    echo "Nenhum celular autorizado encontrado via adb. Conecte o cabo (ou rode adb connect ip:porta) e aceite a depuração." >&2
    exit 1
  fi
  if [[ ${#PREFERRED[@]} -gt 1 ]]; then
    echo "Mais de um celular conectado (${PREFERRED[*]}). Escolha um com --serial." >&2
    exit 1
  fi
  if [[ ${#PREFERRED[@]} -eq 1 ]]; then
    TARGET="${PREFERRED[0]}"
  else
    TARGET="${READY[0]}"
  fi
fi

REMOTE="/sdcard/Android/data/$PACKAGE/files/config.json"
echo "Enviando $CONFIG -> $TARGET:$REMOTE"
adb -s "$TARGET" push "$CONFIG" "$REMOTE"

if [[ -n "$WIDGET_ID" ]]; then
  echo "Vinculando o widget id $WIDGET_ID ao perfil '$PROFILE' e recarregando..."
  adb -s "$TARGET" shell am broadcast -n "$PACKAGE/.widget.RefreshReceiver" -a "$PACKAGE.ACTION_REFRESH" --ei widget_id "$WIDGET_ID" --es profile "$PROFILE"
else
  echo "Pedindo ao widget para recarregar..."
  adb -s "$TARGET" shell am broadcast -n "$PACKAGE/.widget.RefreshReceiver" -a "$PACKAGE.ACTION_REFRESH"
fi

echo "Pronto. Veja o widget na tela inicial (ou toque no botão de atualizar dele)."
