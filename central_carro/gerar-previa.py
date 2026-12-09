"""Monta previa-pronta.html com as fotos das telas embutidas (abre em qualquer navegador, sem servidor).
Rodar depois de `gradle :app:recordPaparazziDebug`."""
import base64, json, pathlib
aqui = pathlib.Path(__file__).parent
imgs = {}
for f in sorted((aqui / "app/src/test/snapshots/images").glob("*.png")):
    chave = f.stem.replace("com.jgcompany.central_", "")
    imgs[chave] = "data:image/png;base64," + base64.b64encode(f.read_bytes()).decode()
html = (aqui / "previa.html").read_text(encoding="utf-8")
html = html.replace("const IMGS = {}; // preenchido por gerar-previa.py", "const IMGS = " + json.dumps(imgs) + ";")
(aqui / "previa-pronta.html").write_text(html, encoding="utf-8")
print(len(imgs), "telas,", round(len(html) / 1e6, 1), "MB")
