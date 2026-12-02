#!/usr/bin/env bash
# ==============================================================================
#  PSC Porto — Inicializador do Servidor Web Java (Terminal)
#  Uso: ./iniciar.sh [porta]
#  Exemplos:
#    ./iniciar.sh        (usa porta padrão 8080 ou próxima porta livre até 8099)
#    ./iniciar.sh 8085   (usa porta 8085 ou próxima porta livre)
# ==============================================================================

set -uo pipefail

# Garante utilitários padrão do macOS no PATH (inclusive quando chamado via Finder)
export PATH="/usr/local/bin:/opt/homebrew/bin:/usr/bin:/bin:/usr/sbin:/sbin:${PATH:-}"

# 1. Resolver automaticamente a raiz do projeto
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
PROJECT_DIR="$SCRIPT_DIR/PatioPortuario"
SRC_DIR="$PROJECT_DIR/src"
OUT_DIR="$PROJECT_DIR/out/production/PatioPortuario"

# Cores ANSI (respeita NO_COLOR e saída não-TTY)
if [ -t 1 ] && [ -z "${NO_COLOR:-}" ]; then
  C_RESET='\033[0m'
  C_BOLD='\033[1m'
  C_DIM='\033[2m'
  C_NAVY='\033[38;5;33m'
  C_CYAN='\033[36m'
  C_GREEN='\033[32m'
  C_YELLOW='\033[33m'
  C_RED='\033[31m'
else
  C_RESET=''
  C_BOLD=''
  C_DIM=''
  C_NAVY=''
  C_CYAN=''
  C_GREEN=''
  C_YELLOW=''
  C_RED=''
fi

print_banner() {
  printf "\n"
  printf "${C_NAVY}${C_BOLD}╔══════════════════════════════════════════════════════════════════════╗${C_RESET}\n"
  printf "${C_NAVY}${C_BOLD}║${C_RESET}  ${C_BOLD}PSC PORTO — Sistema de Gestão de Pátio Portuário (Servidor Web)${C_RESET}     ${C_NAVY}${C_BOLD}║${C_RESET}\n"
  printf "${C_NAVY}${C_BOLD}╚══════════════════════════════════════════════════════════════════════╝${C_RESET}\n"
}

info() {
  printf "${C_CYAN}[INFO]${C_RESET} %s\n" "$1"
}

ok() {
  printf "${C_GREEN}[ OK ]${C_RESET} %s\n" "$1"
}

warn() {
  printf "${C_YELLOW}[AVISO]${C_RESET} %s\n" "$1"
}

erro() {
  printf "${C_RED}${C_BOLD}[ERRO]${C_RESET} %s\n" "$1" >&2
}

# 2. Detectar automaticamente o JDK 27 (com fallbacks seguros)
detectar_jdk() {
  JAVAC_BIN=""
  JAVA_BIN=""
  JDK_ORIGEM=""

  # 1) OpenJDK 27 na pasta de JVMs do usuário (macOS)
  local jdk27_home="$HOME/Library/Java/JavaVirtualMachines/openjdk-27/Contents/Home"
  if [ -x "$jdk27_home/bin/javac" ] && [ -x "$jdk27_home/bin/java" ]; then
    JAVAC_BIN="$jdk27_home/bin/javac"
    JAVA_BIN="$jdk27_home/bin/java"
    JDK_ORIGEM="OpenJDK 27 ($jdk27_home)"
    return 0
  fi

  # 2) Fallback para JAVA_HOME
  if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/javac" ] && [ -x "$JAVA_HOME/bin/java" ]; then
    JAVAC_BIN="$JAVA_HOME/bin/javac"
    JAVA_BIN="$JAVA_HOME/bin/java"
    JDK_ORIGEM="JAVA_HOME ($JAVA_HOME)"
    return 0
  fi

  # 3) Fallback para /usr/libexec/java_home (macOS)
  if [ -x "/usr/libexec/java_home" ]; then
    local mac_java_home=""
    mac_java_home="$(/usr/libexec/java_home -v 27 2>/dev/null || true)"
    if [ -z "$mac_java_home" ]; then
      mac_java_home="$(/usr/libexec/java_home 2>/dev/null || true)"
    fi
    if [ -n "$mac_java_home" ] && [ -x "$mac_java_home/bin/javac" ] && [ -x "$mac_java_home/bin/java" ]; then
      JAVAC_BIN="$mac_java_home/bin/javac"
      JAVA_BIN="$mac_java_home/bin/java"
      JDK_ORIGEM="/usr/libexec/java_home ($mac_java_home)"
      return 0
    fi
  fi

  # 4) Fallback para javac/java no PATH
  local path_javac=""
  local path_java=""
  path_javac="$(command -v javac 2>/dev/null || true)"
  path_java="$(command -v java 2>/dev/null || true)"
  if [ -n "$path_javac" ] && [ -x "$path_javac" ] && [ -n "$path_java" ] && [ -x "$path_java" ]; then
    JAVAC_BIN="$path_javac"
    JAVA_BIN="$path_java"
    JDK_ORIGEM="PATH ($path_java)"
    return 0
  fi

  return 1
}

porta_ocupada() {
  local porta_teste="$1"
  if command -v lsof >/dev/null 2>&1; then
    local saida_lsof=""
    saida_lsof="$(lsof -nP -iTCP:"$porta_teste" -sTCP:LISTEN 2>/dev/null || true)"
    if [ -n "$saida_lsof" ]; then
      return 0
    fi
    return 1
  fi
  return 1
}

# ==================== INÍCIO DO FLUXO ====================

print_banner

# Ajuda rápida
if [ "${1:-}" = "-h" ] || [ "${1:-}" = "--help" ]; then
  printf "Uso: %s [porta]\n" "$0"
  printf "  porta : número inteiro entre 1024 e 65535 (padrão: 8080)\n\n"
  exit 0
fi

# 3. Validar porta informada (ou usar padrão 8080)
PORTA_SOLICITADA="${1:-8080}"
if [[ ! "$PORTA_SOLICITADA" =~ ^[0-9]+$ ]]; then
  erro "Porta inválida: '$PORTA_SOLICITADA'."
  printf "       Informe um número inteiro entre 1024 e 65535 (exemplo: ./iniciar.sh 8080).\n\n" >&2
  exit 1
fi
PORTA_SOLICITADA=$((10#$PORTA_SOLICITADA))
if [ "$PORTA_SOLICITADA" -lt 1024 ] || [ "$PORTA_SOLICITADA" -gt 65535 ]; then
  erro "Porta fora do intervalo permitido: '$PORTA_SOLICITADA'."
  printf "       Informe uma porta entre 1024 e 65535 (exemplo: ./iniciar.sh 8080).\n\n" >&2
  exit 1
fi

# 4. Validar estrutura do código-fonte
if [ ! -d "$SRC_DIR" ]; then
  erro "Diretório de código-fonte não encontrado: $SRC_DIR"
  printf "       Verifique se este script está na raiz do projeto PSC Porto.\n\n" >&2
  exit 1
fi

# 5. Detectar JDK
if ! detectar_jdk; then
  erro "JDK (javac e java) não encontrado neste Mac."
  printf "       Locais verificados:\n" >&2
  printf "         1. \$HOME/Library/Java/JavaVirtualMachines/openjdk-27/Contents/Home/bin\n" >&2
  printf "         2. \$JAVA_HOME/bin\n" >&2
  printf "         3. /usr/libexec/java_home\n" >&2
  printf "         4. PATH do sistema\n" >&2
  printf "       Instale o OpenJDK 27 (ou configure JAVA_HOME) e tente novamente.\n\n" >&2
  exit 1
fi

JAVA_VERSAO="$("$JAVA_BIN" -version 2>&1 | head -n 1)"
ok "JDK detectado: $JDK_ORIGEM"
printf "       ${C_DIM}%s${C_RESET}\n" "$JAVA_VERSAO"

# 6. Compilar automaticamente todos os arquivos .java de PatioPortuario/src
mkdir -p "$OUT_DIR"

JAVA_FILES=()
while IFS= read -r -d '' arquivo; do
  JAVA_FILES+=("$arquivo")
done < <(find "$SRC_DIR" -type f -name '*.java' -print0)

if [ "${#JAVA_FILES[@]}" -eq 0 ]; then
  erro "Nenhum arquivo .java encontrado em: $SRC_DIR"
  exit 1
fi

info "Compilando ${#JAVA_FILES[@]} arquivos Java para PatioPortuario/out/production/PatioPortuario..."
if ! "$JAVAC_BIN" -encoding UTF-8 -d "$OUT_DIR" "${JAVA_FILES[@]}"; then
  printf "\n"
  erro "Falha na compilação Java (javac retornou erro)."
  printf "       Corrija os erros acima antes de iniciar o servidor PSC Porto.\n\n" >&2
  exit 1
fi
ok "Compilação concluída com sucesso (${#JAVA_FILES[@]} arquivos .java)."

# 7. Verificar disponibilidade da porta (fallback automático até 8099 para padrão 8080)
PORTA="$PORTA_SOLICITADA"
MAX_PORTA=$((PORTA_SOLICITADA + 19))
if [ "$MAX_PORTA" -gt 65535 ]; then
  MAX_PORTA=65535
fi

if porta_ocupada "$PORTA"; then
  warn "A porta $PORTA já está ocupada por outro processo."
  info "Buscando automaticamente a próxima porta livre (até $MAX_PORTA)..."
  PORTA_ENCONTRADA=""
  CANDIDATA=$((PORTA + 1))
  while [ "$CANDIDATA" -le "$MAX_PORTA" ]; do
    if ! porta_ocupada "$CANDIDATA"; then
      PORTA_ENCONTRADA="$CANDIDATA"
      break
    fi
    CANDIDATA=$((CANDIDATA + 1))
  done

  if [ -z "$PORTA_ENCONTRADA" ]; then
    erro "Nenhuma porta livre encontrada entre $PORTA_SOLICITADA e $MAX_PORTA."
    printf "       Encerre o processo que ocupa a porta ou escolha outra: ./iniciar.sh 9000\n\n" >&2
    exit 1
  fi

  PORTA="$PORTA_ENCONTRADA"
  printf "${C_CYAN}${C_BOLD}[PORTA]${C_RESET} Porta livre selecionada automaticamente: ${C_YELLOW}${C_BOLD}%s${C_RESET}\n" "$PORTA"
else
  ok "Porta $PORTA disponível."
fi

URL="http://localhost:$PORTA"

# 8. Banner informativo antes de subir o servidor
printf "\n"
printf "${C_GREEN}${C_BOLD}════════════════════════════════════════════════════════════════════════${C_RESET}\n"
printf "  ${C_BOLD}Servidor Web PSC Porto iniciando...${C_RESET}\n"
printf "  ${C_CYAN}URL de acesso  :${C_RESET} ${C_BOLD}%s${C_RESET}\n" "$URL"
printf "  ${C_CYAN}Diretório raiz :${C_RESET} %s\n" "$SCRIPT_DIR"
printf "  ${C_YELLOW}Encerramento   :${C_RESET} Pressione ${C_BOLD}Ctrl+C${C_RESET} para encerrar com segurança e travar a planilha.\n"
printf "${C_GREEN}${C_BOLD}════════════════════════════════════════════════════════════════════════${C_RESET}\n\n"

# 9. Abrir navegador padrão do macOS em background após servidor ficar pronto (ou 1.5s)
if command -v open >/dev/null 2>&1; then
  (
    sleep 1.5
    if command -v lsof >/dev/null 2>&1; then
      for _ in 1 2 3 4 5 6 7 8 9 10; do
        if [ -n "$(lsof -nP -iTCP:"$PORTA" -sTCP:LISTEN 2>/dev/null || true)" ]; then
          open "$URL" >/dev/null 2>&1
          exit 0
        fi
        sleep 0.3
      done
    else
      open "$URL" >/dev/null 2>&1
    fi
  ) &
fi

# 10. Executar servidor Java em primeiro plano a partir da raiz do projeto
cd "$SCRIPT_DIR"
"$JAVA_BIN" -cp "$OUT_DIR" Web.ServidorWebPorto "$PORTA"
SERVER_EXIT=$?

if [ "$SERVER_EXIT" -eq 0 ] || [ "$SERVER_EXIT" -eq 130 ]; then
  printf "\n"
  ok "Servidor PSC Porto encerrado com segurança. Planilha protegida."
  exit 0
fi

printf "\n"
erro "O servidor PSC Porto encerrou inesperadamente (código de saída: $SERVER_EXIT)."
exit "$SERVER_EXIT"
