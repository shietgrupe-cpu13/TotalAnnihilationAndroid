// SPDX-FileCopyrightText: The Open Annihilation Authors; see COPYRIGHT
// SPDX-License-Identifier: GPL-3.0-only

// The card reads a turned frame back as RGBA and the match's layer is RGB:
// this is that copy, four pixels a step through 32-bit words so the compiler
// can vectorise it, and one pixel at a time for the tail. It changes no
// channel: the result is byte for byte the per-pixel copy it replaces.
#pragma once

#include <algorithm>
#include <cstddef>
#include <cstdint>
#include <cstring>
#include <span>

namespace oa::app {

/// Copies RGBA pixels to packed RGB.
///
/// The word order written here is little-endian, as every platform the game
/// runs on is: a pixel's 32-bit word is A<<24 | B<<16 | G<<8 | R.
///
/// @param source the RGBA pixels, four bytes each
/// @param target the RGB bytes; min(source pixels, target/3) pixels are written
inline void copy_rgba_to_rgb(std::span<const uint8_t> source, std::span<uint8_t> target) noexcept {
    const std::size_t pixels = std::min(target.size() / 3, source.size() / 4);
    const uint8_t* in = source.data();
    uint8_t* out = target.data();
    std::size_t index = 0;
    for (; index + 4 <= pixels; index += 4, in += 16, out += 12) {
        uint32_t a{}, b{}, c{}, d{};
        std::memcpy(&a, in, 4);
        std::memcpy(&b, in + 4, 4);
        std::memcpy(&c, in + 8, 4);
        std::memcpy(&d, in + 12, 4);
        // R0 G0 B0 R1
        const uint32_t first = (a & 0xFFu) | (((a >> 8) & 0xFFu) << 8) |
                               (((a >> 16) & 0xFFu) << 16) | ((b & 0xFFu) << 24);
        // G1 B1 R2 G2
        const uint32_t second = ((b >> 8) & 0xFFu) | (((b >> 16) & 0xFFu) << 8) |
                                ((c & 0xFFu) << 16) | (((c >> 8) & 0xFFu) << 24);
        // B2 R3 G3 B3
        const uint32_t third = ((c >> 16) & 0xFFu) | ((d & 0xFFu) << 8) |
                               (((d >> 8) & 0xFFu) << 16) | (((d >> 16) & 0xFFu) << 24);
        std::memcpy(out, &first, 4);
        std::memcpy(out + 4, &second, 4);
        std::memcpy(out + 8, &third, 4);
    }
    for (; index < pixels; ++index, in += 4, out += 3)
        std::memcpy(out, in, 3);
}

} // namespace oa::app
