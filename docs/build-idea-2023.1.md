# IDEA 2023.1.7 compatibility build

- Upstream branch: `main` (same commit as `codex/epub-media-and-footnote`).
- Source commit: `f8abd60bc1ef06dcd2f6dcff8fd00512db5737aa`.
- Upstream version: `0.11.6`; local package version: `0.11.6-idea2023.1`.
- Target: IntelliJ IDEA Ultimate 2023.1.7, build `231.9423.9`, Java 17.
- Package: `build/distributions/Novel-Reader-0.11.6-idea2023.1.zip`.

The upstream Gradle build targets IDEA 2026.1.3 and Java 21. This separate
compatibility build uses the installed IDEA 2023.1.7 SDK, its Kotlin 1.8.21
compiler, and its JBR 17. It packages the Kotlin runtime and all original
resources, including the dictionary and its license.

Two source adjustments are included: execute browser JavaScript through
`cefBrowser.executeJavaScript`, and use an explicit null check for next-chapter
availability so Kotlin 1.8 can smart-cast the book. The upstream Gradle files
are unchanged.

Rebuild on this Mac from the repository root:

```sh
python3 scripts/build-idea-2023.py
```

Override `IDEA_SDK` to point to another IDEA 2023.1 installation's `Contents`
directory if needed. The script checks ZIP/JAR integrity, Java 17 bytecode,
and inclusion of dictionary resources. The descriptor limits compatibility
to the `231.*` release line.

Validation completed: full compilation against the installed SDK; UTF-8 and
GBK TXT loading with chapter detection; EPUB parsing with a footnote; bundled
character and phrase dictionary lookups; loading all 185 plugin classes and
resolving their declared member types against IDEA 2023.1.7. Full interactive
IDE installation and browser behavior have not been tested.

Install the ZIP directly, without extracting it, using Settings → Plugins →
gear menu → Install Plugin from Disk, then restart IDEA if prompted.
