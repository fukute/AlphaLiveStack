# Third-party notices

## OpenMemories: Framework

`stubs/` declares the Sony classes the app calls. The files are generated (`tools/dev/stubs.py`) from the signatures in
[OpenMemories: Framework](https://github.com/ma1co/OpenMemories-Framework); they are used to compile and are not part of the APK.
How to call those classes was learnt from that project, [PMCADemo](https://github.com/ma1co/PMCADemo) (ma1co),
[BetterManual](https://github.com/obs1dium/BetterManual) (Martin Tofall) and
[TimeLapse](https://github.com/jonasjuffinger/TimeLapse) (Jonas Juffinger), all under the MIT License.

```
The MIT License (MIT)

Copyright (c) 2016 ma1co

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## VL Gothic

`assets/font.ttf` is a subset (only the characters the app shows) of VL PGothic. Its licences, as shipped by Debian:

```
Format: https://www.debian.org/doc/packaging-manuals/copyright-format/1.0/
Upstream-Name: VLGothic
Upstream-Contact: Daisuke SUZUKI <daisuke@vinelinux.org>,
                  Project Vine <Vine@vinelinux.org>
Source: https://osdn.net/projects/vlgothic/releases/

Files: *
Copyright: 1990-2003 Wada Laboratory, the University of Tokyo.
           2003-2004 Electronic Font Open Laboratory (/efont/).
           2003-2014 M+ FONTS PROJECT
           2006-2014 Daisuke SUZUKI <daisuke@vinelinux.org>
           2006-2014 Project Vine <Vine@vinelinux.org>
License: M+Font and SazanamiFont and BSD-3-Clause

Files: debian/*
Copyright: 2006-2017 Hideki Yamane <henrich@debian.org>
License: GPL-2+

License: BSD-3-Clause
 Redistribution and use in source and binary forms, with or without
 modification, are permitted provided that the following conditions
 are met:
 1. Redistributions of source code must retain the above copyright notice,
    this list of conditions and the following disclaimer.
 2. Redistributions in binary form must reproduce the above copyright notice,
    this list of conditions and the following disclaimer in the documentation
    and/or other materials provided with the distribution.
 3. Neither the name of the Wada Laboratory, the University of Tokyo nor
    the names of its contributors may be used to endorse or promote products
    derived from this software without specific prior written permission.
 .
 THIS SOFTWARE IS PROVIDED BY WADA LABORATORY, THE UNIVERSITY OF TOKYO AND
 CONTRIBUTORS ``AS IS'' AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT
 NOT LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A
 PARTICULAR PURPOSE ARE DISCLAIMED.  IN NO EVENT SHALL THE LABORATORY OR
 CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL,
 EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO,
 PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS;
 OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY,
 WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR
 OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF
 ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.

License: M+Font
 These fonts are free software.
 .
 Unlimited permission is granted to use, copy, and distribute it, with
 or without modification, either commercially and noncommercially.
 THESE FONTS ARE PROVIDED "AS IS" WITHOUT WARRANTY.

License: SazanamiFont
 Binary data is handled equivalent to source code license.  However,
 there is no limitation and the below description is not applied
 as for in order not to reuse as font (ex: font is embedded to documents).

License: GPL-2+
 This program is free software; you can redistribute it and/or modify
 it under the terms of the GNU General Public License as published by
 the Free Software Foundation; either version 2, or (at your option)
 any later version.
 .
 On Debian systems, the complete text of version 2 of the
 General Public License can be found in `/usr/share/common-licenses/GPL-2'.

```

## dcraw / LibRaw

The layout of Sony's compressed RAW and the colour matrix of the ILCE-7S are the ones known from dcraw and LibRaw. No code
of theirs is included; LibRaw (through rawpy) is used by the tests as a reference.

## Sony-PMCA-RE

`tools/install_camera.sh` downloads and runs [Sony-PMCA-RE](https://github.com/ma1co/Sony-PMCA-RE) (MIT License, ma1co). It is not included.

Sony, α and PlayMemories are trademarks of Sony. This project is not affiliated with Sony.
