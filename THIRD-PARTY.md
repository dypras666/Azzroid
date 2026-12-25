# What comes from others

Azzroid itself is under the [MIT licence](LICENSE). These parts of the repository are not ours, or were made from the work of others:

| File | What it is | Licence |
| --- | --- | --- |
| `assets/Inter-*.ttf` | The typeface [Inter](https://github.com/rsms/inter) | SIL Open Font License 1.1, in `assets/Inter-LICENSE.txt` |
| `assets/JetBrainsMono-Regular.ttf` | The typeface [JetBrains Mono](https://github.com/JetBrains/JetBrainsMono) | SIL Open Font License 1.1, in `assets/JetBrainsMono-OFL.txt` |
| `assets/roots.der` | The certificates of the authorities that Mozilla trusts, taken from [webpki-roots](https://github.com/rustls/webpki-roots) by `tools/roots.py` | [CDLA-Permissive-2.0](https://cdla.dev/permissive-2-0/) |
| `assets/suffixes.gz` | The [Public Suffix List](https://publicsuffix.org/list/) without its comments, made by `tools/suffixes.py` | [Mozilla Public License 2.0](https://mozilla.org/MPL/2.0/) |
| `assets/zones.z` | The [time zone database](https://www.iana.org/time-zones), packed by `tools/zones.py` | Public domain |
| `assets/unicode.bin` | Properties of characters from the Unicode Character Database, made by `tools/Unicode.java` | Unicode License V3, below |
| `library/src/azz/time/DateNames.java` | Names of months and days from the Unicode Common Locale Data Repository, made by `tools/DateNames.java` | Unicode License V3, below |
| `src/locale.rs` | How languages write numbers and money, and their plural forms, from the same place | Unicode License V3, below |
| `assets/attrs.txt`, `styles.txt`, `facts.gz` | Names, numbers and types of what is public in Android's programming interface, without any code. Every APK refers to them. `facts.gz` is made by `library/facts.sh` | Android's interface is part of the [Android Open Source Project](https://source.android.com/license), Apache License 2.0 |

The crates that `Cargo.toml` names are fetched when Azzroid is built, and each has its own licence: MIT, Apache 2.0, BSD, ISC,
Zlib or CDLA-Permissive-2.0.

The siger in the icon is the mark of [SigerOS](https://github.com/dypras666/SigerOS).

Android is a trademark of Google LLC. Azzroid has nothing to do with Google.

## Unicode License V3

```
UNICODE LICENSE V3

COPYRIGHT AND PERMISSION NOTICE

Copyright © 1991-2023 Unicode, Inc.

NOTICE TO USER: Carefully read the following legal agreement. BY
DOWNLOADING, INSTALLING, COPYING OR OTHERWISE USING DATA FILES, AND/OR
SOFTWARE, YOU UNEQUIVOCALLY ACCEPT, AND AGREE TO BE BOUND BY, ALL OF THE
TERMS AND CONDITIONS OF THIS AGREEMENT. IF YOU DO NOT AGREE, DO NOT
DOWNLOAD, INSTALL, COPY, DISTRIBUTE OR USE THE DATA FILES OR SOFTWARE.

Permission is hereby granted, free of charge, to any person obtaining a
copy of data files and any associated documentation (the "Data Files") or
software and any associated documentation (the "Software") to deal in the
Data Files or Software without restriction, including without limitation
the rights to use, copy, modify, merge, publish, distribute, and/or sell
copies of the Data Files or Software, and to permit persons to whom the
Data Files or Software are furnished to do so, provided that either (a)
this copyright and permission notice appear with all copies of the Data
Files or Software, or (b) this copyright and permission notice appear in
associated Documentation.

THE DATA FILES AND SOFTWARE ARE PROVIDED "AS IS", WITHOUT WARRANTY OF ANY
KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF
MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT OF
THIRD PARTY RIGHTS.

IN NO EVENT SHALL THE COPYRIGHT HOLDER OR HOLDERS INCLUDED IN THIS NOTICE
BE LIABLE FOR ANY CLAIM, OR ANY SPECIAL INDIRECT OR CONSEQUENTIAL DAMAGES,
OR ANY DAMAGES WHATSOEVER RESULTING FROM LOSS OF USE, DATA OR PROFITS,
WHETHER IN AN ACTION OF CONTRACT, NEGLIGENCE OR OTHER TORTIOUS ACTION,
ARISING OUT OF OR IN CONNECTION WITH THE USE OR PERFORMANCE OF THE DATA
FILES OR SOFTWARE.

Except as contained in this notice, the name of a copyright holder shall
not be used in advertising or otherwise to promote the sale, use or other
dealings in these Data Files or Software without prior written
authorization of the copyright holder.
```
