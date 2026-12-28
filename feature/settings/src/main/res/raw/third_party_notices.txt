# Third-party notices

FazePod is free software under version 3 of the GNU General Public License (GPL-3.0-only). The complete text is in the LICENSE file.

Copyright (C) 2026 The FazePod authors

FazePod builds on the public work of other projects. This document lists what it uses, where, and under which terms. The history of the repository shows every change with its date.

## LibrePods

https://github.com/librepods-org/librepods

LibrePods - AirPods liberated from Apple’s ecosystem

Copyright (C) 2025 LibrePods contributors

License: GNU General Public License, version 3 or any later version. FazePod uses it under version 3.

Version consulted: 89356c0.

What FazePod follows:

- ClassicSocket.kt: the list of BluetoothSocket constructors, its order and the way it is tried, from BluetoothConnectionManager.kt.
- AapOpcodes.kt and AapFrameCodec.kt: the service UUID, the PSM, the three opening packets, message codes, setting identifiers and AirPods 5 model numbers, from AirPodsService.kt, AACPManager.kt, Packets.kt, AirPods.kt and the protocol notes in docs.
- BleProximitySpec.kt: message layout and model identifiers, from BLEManager.kt.

These files were adapted for FazePod in December 2026 and changed since. They are not the original LibrePods files. The GPL gives no rights to the LibrePods name or logo, and FazePod is not affiliated with that project.

## CAPod

https://github.com/d4rken-org/capod

Published by d4rken-org. The files consulted carry no copyright line.

License: GNU General Public License, version 3. CAPod excludes from it its icons, logos, mascots and marketing materials, its animations and videos, its documentation, its Google Play screenshots, texts and descriptions, and its translations. FazePod is not meant to include any of that material. Please report it if you find some.

Version consulted: 1c2bb94.

What FazePod follows:

- ClassicL2capTransport.kt: the rule and the times that decide when a noise mode reported by the earbuds is settled, from AapAncController.kt and AapSessionEngine.kt.
- PodsController.kt: waiting for the answer to a command, one retry and the notice of a refusal, from AapOutboundController.kt.
- AapOpcodes.kt and AapFrameCodec.kt: message details and model numbers, from AapPodState.kt, DefaultAapDeviceProfile.kt and PodModel.kt.
- BleProximitySpec.kt: message layout, lid and wear bits, and AirPods and Beats model identifiers, from ProximityPairing.kt, DualApplePods.kt, PodModel.kt and the classes of each device.
- Tests in early commits of this repository contain captured advertisements copied from the CAPod tests. The current tests use synthetic data.

These files were adapted for FazePod in December 2026 and changed since. They are not the original CAPod files, and FazePod is not affiliated with that project.

## pods-battery

https://github.com/paulheyes-wq/pods-battery

Version consulted: ff43f0c.

What FazePod follows: the last part of classicSocket in ClassicSocket.kt, which calls two internal Android methods through AndroidHiddenApiBypass, from openSocket in AapClient.kt. It was adapted in December 2026.

MIT License

Copyright (c) 2026 paulheyes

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

## Libraries under the Apache License 2.0

These libraries are part of the installed app, without changes to their source. The build shrinks and optimizes their compiled code. The complete license is in feature/settings/src/main/res/raw/apache_2_0.txt and, in the app, under About, Licenses.

AndroidHiddenApiBypass
https://github.com/LSPosed/AndroidHiddenApiBypass
Copyright (C) 2021-2025 LSPosed

AndroidX, including Jetpack Compose, Material 3, Glance and WorkManager
https://github.com/androidx/androidx
Copyright The Android Open Source Project. Each source file states its year.

Kotlin standard library
https://github.com/JetBrains/kotlin
Copyright 2010-2024 JetBrains s.r.o and respective authors and developers

kotlinx.coroutines library
https://github.com/Kotlin/kotlinx.coroutines
Copyright 2016-2025 JetBrains s.r.o and contributors

Other libraries that these bring in: kotlinx.serialization, kotlinx.atomicfu and JetBrains annotations (JetBrains s.r.o.), JSpecify (Copyright 2018-2020 The JSpecify Authors) and the ListenableFuture interface of Guava (Copyright (C) 2007 The Guava Authors).

## Protocol Buffers

https://github.com/protocolbuffers/protobuf

Glance includes a copy of the Protocol Buffers runtime, under this license:

Copyright 2008 Google Inc.  All rights reserved.

Redistribution and use in source and binary forms, with or without
modification, are permitted provided that the following conditions are
met:

    * Redistributions of source code must retain the above copyright
notice, this list of conditions and the following disclaimer.
    * Redistributions in binary form must reproduce the above
copyright notice, this list of conditions and the following disclaimer
in the documentation and/or other materials provided with the
distribution.
    * Neither the name of Google Inc. nor the names of its
contributors may be used to endorse or promote products derived from
this software without specific prior written permission.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS
"AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT
LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR
A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT
OWNER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL,
SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT
LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE,
DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY
THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
(INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.

Code generated by the Protocol Buffer compiler is owned by the owner
of the input file used when generating it.  This code is not
standalone and requires a support library to be linked with it.  This
support library is itself covered by the above license.

## Trademarks

FazePod is an independent project. It is not affiliated with, sponsored by or endorsed by Apple Inc. AirPods is a trademark of Apple Inc., registered in the U.S. and other countries and regions.
