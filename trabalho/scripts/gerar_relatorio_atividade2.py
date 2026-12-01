#!/usr/bin/env python3
"""Gera o PDF da atividade 2 na raiz, com o estilo do Diario de Bordo existente."""
import base64
import html
import re
import shutil
import subprocess
import tempfile
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
FONTE = ROOT / "trabalho/docs/RELATORIO_COMPLEMENTACAO_ATIVIDADE2.md"
DESTINO = ROOT / "Relatório de Complementação - Atividade 2.pdf"
FONTES = {
    400: "UcCO3FwrK3iLTeHuS_nVMrMxCp50SjIw2boKoduKmMEVuLyfMZg.ttf",
    500: "UcCO3FwrK3iLTeHuS_nVMrMxCp50SjIw2boKoduKmMEVuI6fMZg.ttf",
    600: "UcCO3FwrK3iLTeHuS_nVMrMxCp50SjIw2boKoduKmMEVuGKYMZg.ttf",
    700: "UcCO3FwrK3iLTeHuS_nVMrMxCp50SjIw2boKoduKmMEVuFuYMZg.ttf",
}


def fontes_css():
    cache = Path.home() / ".cache/trab-maligno/fontes-inter"
    cache.mkdir(parents=True, exist_ok=True)
    regras = []
    for peso, nome in FONTES.items():
        arquivo = cache / nome
        if not arquivo.exists():
            with urllib.request.urlopen("https://fonts.gstatic.com/s/inter/v20/" + nome,
                                        timeout=30) as resposta:
                arquivo.write_bytes(resposta.read())
        dados = base64.b64encode(arquivo.read_bytes()).decode()
        regras.append("@font-face {font-family:Inter;font-style:normal;font-weight:"
                      + str(peso) + ";src:url(data:font/ttf;base64," + dados
                      + ") format('truetype');}")
    return "\n".join(regras)


def inline(texto):
    texto = html.escape(texto)
    texto = re.sub(r"`([^`]+)`", r"<code>\1</code>", texto)
    texto = re.sub(r"\*\*([^*]+)\*\*", r"<strong>\1</strong>", texto)
    def link(match):
        url = ("https://github.com/pedrodaou/trabalho-maligno-2026-2/blob/main/"
               "trabalho/docs/" + match[2])
        return f'<a href="{url}">{match[1]}</a>'
    return re.sub(r"\[([^]]+)\]\(([^)]+)\)", link, texto)


def conteudo():
    texto = FONTE.read_text(encoding="utf-8")
    titulo, restante = texto.split("\n", 1)
    saida = ["<h1>" + inline(titulo.removeprefix("# ")) + "</h1>"]
    secoes = re.split(r"^## ", restante, flags=re.MULTILINE)
    metadados = re.findall(r"\*\*([^*]+):\*\*\s+([^\n]+)", secoes[0])
    saida.append('<table class="identificacao"><thead><tr><th>Identificação</th>'
                 '<th>Informação</th></tr></thead><tbody>')
    for chave, valor in metadados:
        saida.append(f"<tr><td>{inline(chave)}</td><td>{inline(valor.strip())}</td></tr>")
    saida.append("</tbody></table>")
    for secao in secoes[1:]:
        titulo, corpo = secao.split("\n", 1)
        saida.append("<h2>" + inline(titulo) + "</h2>")
        lista = False
        for bloco in re.split(r"\n\s*\n", corpo.strip()):
            paragrafo = " ".join(linha.strip() for linha in bloco.splitlines())
            item = re.match(r"^\d+\.\s+(.*)", paragrafo)
            if item:
                if not lista:
                    saida.append("<ol>")
                    lista = True
                saida.append("<li>" + inline(item[1]) + "</li>")
            else:
                if lista:
                    saida.append("</ol>")
                    lista = False
                saida.append("<p>" + inline(paragrafo) + "</p>")
        if lista:
            saida.append("</ol>")
    return "\n".join(saida)


def main():
    chrome = shutil.which("google-chrome") or shutil.which("chromium")
    if not chrome:
        raise SystemExit("Instale Google Chrome ou Chromium para gerar o PDF.")
    css = fontes_css() + """
    @page {
      size: A4; margin: 23mm 25mm 20mm;
      @bottom-left { content: 'Relatório de complementação — Atividade 2 · Grupo 10';
        font-family: Inter, sans-serif; font-size: 7pt; color: #777; }
      @bottom-right { content: counter(page); font-family: Inter, sans-serif;
        font-size: 7pt; color: #777; }
    }
    * { box-sizing: border-box; }
    body { margin: 0; font-family: Inter, sans-serif; color: #111;
      font-size: 10.5pt; line-height: 1.43; }
    h1 { font-size: 27pt; line-height: 1.16; font-weight: 700; margin: 0 0 22px; }
    h2 { font-size: 17pt; line-height: 1.3; font-weight: 600;
      margin: 22px 0 10px; break-after: avoid; }
    p { margin: 0 0 10px; orphans: 3; widows: 3; }
    strong { font-weight: 600; }
    table { width: 100%; border-collapse: collapse; font-size: 10pt;
      line-height: 1.4; margin-bottom: 19px; break-inside: avoid; }
    th, td { border: 1px solid #e2e2e2; text-align: left;
      vertical-align: top; padding: 6px 8px; }
    th { background: #f7f6f3; font-weight: 600; }
    td:first-child { width: 34%; }
    ol { margin: 0; padding-left: 22px; }
    li { margin-bottom: 12px; padding-left: 3px; break-inside: avoid; }
    code { font-family: 'DejaVu Sans Mono', monospace; font-size: .86em;
      color: #ee5253; background: #f1f1f1; border-radius: 3px;
      padding: 1px 3px; overflow-wrap: anywhere; }
    a { color: inherit; text-decoration: underline; text-underline-offset: 2px; }
    """
    documento = ('<!doctype html><html lang="pt-BR"><head><meta charset="utf-8">'
                 '<title>Relatório de complementação — Atividade 2 — Grupo 10</title>'
                 f'<style>{css}</style></head><body>{conteudo()}</body></html>')
    with tempfile.TemporaryDirectory(prefix="ppd-relatorio-atividade2-") as pasta:
        pasta = Path(pasta)
        pagina = pasta / "relatorio.html"
        pagina.write_text(documento, encoding="utf-8")
        resultado = subprocess.run([
            chrome, "--headless", "--no-sandbox", "--disable-gpu",
            "--no-pdf-header-footer", "--generate-pdf-document-outline",
            "--allow-file-access-from-files", "--run-all-compositor-stages-before-draw",
            "--virtual-time-budget=3000", "--user-data-dir=" + str(pasta / "perfil"),
            "--print-to-pdf=" + str(DESTINO), pagina.as_uri(),
        ], capture_output=True, text=True, timeout=60)
        if resultado.returncode != 0 or not DESTINO.is_file():
            raise SystemExit("Falha ao gerar PDF: " + resultado.stderr)
    print(DESTINO)


if __name__ == "__main__":
    main()
