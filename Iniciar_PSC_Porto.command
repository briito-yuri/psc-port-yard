#!/usr/bin/env bash
# ==============================================================================
#  PSC Porto — Atalho de Duplo-Clique para macOS Finder (.command)
#  Compila e inicia o servidor Web Java delegando para iniciar.sh.
#  Em caso de erro, mantém a janela do Terminal aberta para leitura.
# ==============================================================================

set -uo pipefail

# Define título amigável na janela do Terminal do macOS
printf '\033]0;PSC Porto — Servidor Web Java\007'

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
INICIAR_SH="$SCRIPT_DIR/iniciar.sh"

pausar_em_erro() {
  printf "\nPressione [ENTER] para fechar esta janela..."
  read -r _
}

cd "$SCRIPT_DIR" || {
  printf "\033[31;1m[ERRO]\033[0m Não foi possível acessar o diretório do projeto: %s\n" "$SCRIPT_DIR" >&2
  pausar_em_erro
  exit 1
}

if [ ! -f "$INICIAR_SH" ]; then
  printf "\033[31;1m[ERRO]\033[0m Script principal não encontrado: %s\n" "$INICIAR_SH" >&2
  printf "       Mantenha 'iniciar.sh' na mesma pasta que 'Iniciar_PSC_Porto.command'.\n" >&2
  pausar_em_erro
  exit 1
fi

/usr/bin/env bash "$INICIAR_SH" "$@"
EXIT_CODE=$?

if [ "$EXIT_CODE" -ne 0 ] && [ "$EXIT_CODE" -ne 130 ]; then
  printf "\n\033[33mO servidor PSC Porto não pôde ser iniciado ou foi interrompido com erro (código %s).\033[0m\n" "$EXIT_CODE"
  pausar_em_erro
  exit "$EXIT_CODE"
fi

exit 0
