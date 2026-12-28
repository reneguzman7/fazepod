# SPDX-FileCopyrightText: 2026 The FazePod authors
# SPDX-License-Identifier: GPL-3.0-only
"""Builds the public site from docs/PRIVACY_POLICY.md. Usage: python docs/site/build.py OUTPUT_FOLDER"""
import pathlib
import sys

import markdown
from markdown.extensions.toc import slugify_unicode

SOURCE = pathlib.Path(__file__).parent.parent / "PRIVACY_POLICY.md"

PAGE = """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="color-scheme" content="light dark">
<title>FazePod Privacy Policy</title>
<style>
body { max-width: 42rem; margin: 0 auto; padding: 2rem 1.25rem 4rem; font: 1rem/1.6 system-ui, sans-serif; }
h1, h2, h3 { line-height: 1.25; }
h2 { margin-top: 2.5rem; }
h3 { margin-top: 2rem; }
section + section { margin-top: 4rem; border-top: 1px solid; }
</style>
</head>
<body>
@CONTENT@
</body>
</html>
"""

# The app links to privacy.html. The root stays free for a future home page.
INDEX = """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta http-equiv="refresh" content="0; url=privacy.html">
<title>FazePod</title>
</head>
<body><a href="privacy.html">FazePod Privacy Policy</a></body>
</html>
"""


def section(text, language):
    # The same heading anchors as GitHub, so that the links inside the policy work in both places.
    toc = {"toc": {"slugify": slugify_unicode}}
    return f'<section lang="{language}">\n{markdown.markdown(text, extensions=["toc"], extension_configs=toc)}\n</section>'


def main(output):
    # A rule separates the two languages. Any other number of parts fails here instead of publishing half a policy.
    english, spanish = SOURCE.read_text(encoding="utf-8").split("\n---\n")
    output.mkdir(parents=True, exist_ok=True)
    content = section(english, "en") + "\n" + section(spanish, "es")
    (output / "privacy.html").write_text(PAGE.replace("@CONTENT@", content), encoding="utf-8")
    (output / "index.html").write_text(INDEX, encoding="utf-8")


if __name__ == "__main__":
    main(pathlib.Path(sys.argv[1]))
