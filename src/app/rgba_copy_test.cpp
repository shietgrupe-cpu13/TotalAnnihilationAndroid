// SPDX-FileCopyrightText: The Open Annihilation Authors; see COPYRIGHT
// SPDX-License-Identifier: GPL-3.0-only

// copy_rgba_to_rgb (rgba_copy.hpp) writes exactly what the per-pixel copy
// writes, for every length including the tail of one to three pixels, and
// leaves the target's bytes past the copied pixels alone.
#include "rgba_copy.hpp"

#include "oa/test/check.hpp"

#include <cstdint>
#include <vector>

int main() {
    for (std::size_t pixels = 0; pixels <= 19; ++pixels) {
        std::vector<uint8_t> source(pixels * 4);
        for (std::size_t at = 0; at < source.size(); ++at)
            source[at] = static_cast<uint8_t>((at * 37 + pixels * 11) & 0xFF);
        // Two spare bytes show that the tail is not written past the pixels.
        std::vector<uint8_t> expected(pixels * 3 + 2, 0xCD);
        std::vector<uint8_t> actual(expected.size(), 0xCD);
        for (std::size_t pixel = 0; pixel < pixels; ++pixel)
            for (std::size_t channel = 0; channel < 3; ++channel)
                expected[pixel * 3 + channel] = source[pixel * 4 + channel];
        oa::app::copy_rgba_to_rgb(source, actual);
        OA_CHECK(actual == expected);
    }
    // A target shorter than the source copies only whole target pixels.
    {
        std::vector<uint8_t> source = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12};
        std::vector<uint8_t> target(5, 0);
        oa::app::copy_rgba_to_rgb(source, target);
        OA_CHECK(target == std::vector<uint8_t>({1, 2, 3, 0, 0}));
    }
    return oa::test::check_exit_status();
}
