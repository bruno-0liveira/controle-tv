#!/usr/bin/env python3
"""Gera o update.json (manifesto de atualização) a partir do APK.

Uso:
  python3 tools/publish-update.py controle-tv-bruno.apk \
      --user SEU_USUARIO --repo SEU_REPOSITORIO \
      --notes "Novidades desta versão"

Lê versionCode/versionName do APK com aapt2 (se disponível);
senão use --version-code/--version-name. Calcula SHA-256 e
tamanho e monta a URL do asset da Release do GitHub:
  https://github.com/<user>/<repo>/releases/download/v<versão>/controle-tv-bruno.apk

Depois: crie a Release v<versão> no GitHub, suba o APK e faça
commit do update.json na branch main (passo a passo em UPDATE.md).
"""
import argparse
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys


def apk_version(apk):
    aapt2 = shutil.which("aapt2") or os.path.expanduser(
        "~/workspace/toolchains/android-sdk/build-tools/"
        "34.0.0/aapt2")
    if not os.path.exists(aapt2):
        return None, None
    out = subprocess.run([aapt2, "dump", "badging", apk],
                         capture_output=True, text=True)
    match = re.search(
        r"versionCode='(\d+)' versionName='([^']+)'", out.stdout)
    if not match:
        return None, None
    return int(match.group(1)), match.group(2)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk")
    parser.add_argument("--user", required=True,
                        help="usuário do GitHub")
    parser.add_argument("--repo", required=True,
                        help="repositório do GitHub")
    parser.add_argument("--notes", default="",
                        help="novidades (texto do diálogo)")
    parser.add_argument("--version-code", type=int)
    parser.add_argument("--version-name")
    parser.add_argument("--min-version-code", type=int, default=0)
    parser.add_argument("--out", default="update.json")
    args = parser.parse_args()

    if not re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9-]{0,38}",
                        args.user):
        sys.exit("Usuário do GitHub inválido.")
    if not re.fullmatch(r"[A-Za-z0-9._-]{1,100}", args.repo) \
            or args.repo in (".", ".."):
        sys.exit("Repositório inválido.")

    code, name = apk_version(args.apk)
    code = args.version_code or code
    name = args.version_name or name
    if not code or not name:
        sys.exit("Não li a versão do APK; informe "
                 "--version-code e --version-name.")

    digest = hashlib.sha256()
    size = 0
    with open(args.apk, "rb") as handle:
        for chunk in iter(lambda: handle.read(65536), b""):
            digest.update(chunk)
            size += len(chunk)

    manifest = {
        "versionCode": code,
        "versionName": name,
        "apkUrl": ("https://github.com/{}/{}/releases/download/"
                   "v{}/controle-tv-bruno.apk"
                   .format(args.user, args.repo, name)),
        "sha256": digest.hexdigest(),
        "sizeBytes": size,
        "notes": args.notes,
    }
    if args.min_version_code:
        manifest["minVersionCode"] = args.min_version_code

    with open(args.out, "w", encoding="utf-8") as handle:
        json.dump(manifest, handle, ensure_ascii=False, indent=2)
        handle.write("\n")
    print("Gerado {}: v{} (código {}), {} bytes".format(
        args.out, name, code, size))
    print("1) Crie a Release v{} e suba {}".format(name, args.apk))
    print("2) Commit do {} na branch main".format(args.out))
    print("3) No app: Configurações avançadas -> Fonte de "
          "atualização -> {}/{}".format(args.user, args.repo))


if __name__ == "__main__":
    main()
