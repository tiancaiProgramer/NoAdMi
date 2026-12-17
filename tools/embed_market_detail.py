"""Embed scoped WebView scripts so the target Context never reads module assets."""
from pathlib import Path
import json

root = Path(__file__).resolve().parents[1]


def embed(asset, class_name):
    script = (root / 'src/main/assets' / asset).read_text(encoding='utf-8').strip()
    output = root / 'src/main/java/io/github/miclean/module' / (class_name + '.java')
    source = (
        'package io.github.miclean.module;\n\n'
        f'// Generated from src/main/assets/{asset} by tools/embed_market_detail.py.\n'
        f'final class {class_name} {{\n'
        '    static String source(){return ' + json.dumps(script, ensure_ascii=False) + ';}\n'
        f'    private {class_name}(){{}}\n'
        '}\n'
    )
    if not output.exists() or output.read_text(encoding='utf-8') != source:
        output.write_text(source, encoding='utf-8')


embed('market-detail.js', 'MarketDetailScript')
embed('game-home.js', 'GameHomeScript')
