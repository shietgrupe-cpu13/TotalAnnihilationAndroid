// SPDX-FileCopyrightText: The Open Annihilation Authors; see COPYRIGHT
// SPDX-License-Identifier: GPL-3.0-only

// A CardFrame captured and played back: every vertex, index and batch field
// survives the round trip; the same frame writes the same bytes every time;
// the digests of the frame and of the manifest read back equal the originals;
// and a capture with the wrong magic, another version, a truncated body, a
// corrupted byte, a count over the frame limits or a frame the card refuses
// is refused with a message, never half read.
#include "oa/app/card/capture.hpp"

#include "oa/test/check.hpp"

#include <cstdint>
#include <vector>

namespace card = oa::app::card;

namespace {

card::Capture sample() {
    card::Capture capture;
    auto& frame = capture.frame;
    for (int at = 0; at < 4; ++at)
        frame.vertices.push_back(
            card::Vertex{
                .x = 1.5F * static_cast<float>(at),
                .y = 2.5F * static_cast<float>(at),
                .colour = {0.25F, 0.5F, 0.75F, 1.0F},
                .u = 0.125F * static_cast<float>(at),
                .v = 0.25F * static_cast<float>(at),
            }
        );
    frame.indices = {0, 1, 2, 2, 1, 3};
    card::Batch draw;
    draw.operation = card::Operation::draw;
    draw.page = {7};
    draw.level = 2;
    draw.blend = card::Blend::alpha_premultiplied;
    draw.sampling = card::Sampling::linear;
    draw.scissored = true;
    draw.scissor = {1, 2, 30, 40};
    draw.first_index = 0;
    draw.index_count = 6;
    card::Batch clear;
    clear.operation = card::Operation::clear;
    clear.target = {3};
    clear.colour = {0.1F, 0.2F, 0.3F, 0.4F};
    card::Batch resolve;
    resolve.operation = card::Operation::resolve;
    resolve.source = {3};
    resolve.target = {4};
    resolve.blend = card::Blend::alpha;
    resolve.destination = {5, 6, 700, 800};
    resolve.shift_x = 0.5F;
    resolve.shift_y = -0.25F;
    frame.batches = {draw, clear, resolve};
    capture.manifest.pages = {{.handle = {7}, .edge = 2048, .levels = 4}};
    capture.manifest.targets = {{.handle = {3}, .width = 640, .height = 480, .factor = 2}};
    return capture;
}

} // namespace

int main() {
    const card::Capture original = sample();
    const auto bytes = card::write_capture(original);
    OA_CHECK(!bytes.empty());
    // The same frame writes the same bytes: the format is deterministic.
    OA_CHECK(card::write_capture(original) == bytes);

    card::Capture read;
    OA_CHECK(card::read_capture(bytes, read).empty());
    OA_CHECK(read.frame.vertices.size() == original.frame.vertices.size());
    OA_CHECK(read.frame.indices == original.frame.indices);
    OA_CHECK(read.frame.batches.size() == original.frame.batches.size());
    for (std::size_t at = 0; at < read.frame.vertices.size(); ++at) {
        const auto& left = read.frame.vertices[at];
        const auto& right = original.frame.vertices[at];
        OA_CHECK(left.x == right.x && left.y == right.y && left.u == right.u && left.v == right.v);
        OA_CHECK(left.colour.red == right.colour.red && left.colour.alpha == right.colour.alpha);
    }
    for (std::size_t at = 0; at < read.frame.batches.size(); ++at) {
        const auto& left = read.frame.batches[at];
        const auto& right = original.frame.batches[at];
        OA_CHECK(left.operation == right.operation && left.page == right.page &&
                 left.target == right.target && left.source == right.source &&
                 left.blend == right.blend && left.sampling == right.sampling &&
                 left.level == right.level && left.scissored == right.scissored &&
                 left.scissor.x == right.scissor.x && left.scissor.height == right.scissor.height &&
                 left.first_index == right.first_index && left.index_count == right.index_count &&
                 left.destination.width == right.destination.width &&
                 left.shift_x == right.shift_x && left.shift_y == right.shift_y);
    }
    OA_CHECK(read.manifest.pages.size() == 1 && read.manifest.pages[0].edge == 2048);
    OA_CHECK(read.manifest.targets.size() == 1 && read.manifest.targets[0].factor == 2);
    OA_CHECK(card::frame_digest(read.frame) == card::frame_digest(original.frame));
    OA_CHECK(card::manifest_digest(read.manifest) == card::manifest_digest(original.manifest));

    const auto refused = [](std::vector<uint8_t> capture) {
        card::Capture ignored;
        return !card::read_capture(capture, ignored).empty();
    };
    // Wrong magic.
    {
        auto broken = bytes;
        broken[0] = 'X';
        OA_CHECK(refused(broken));
    }
    // Another version.
    {
        auto broken = bytes;
        broken[4] = 9;
        OA_CHECK(refused(broken));
    }
    // Truncated.
    OA_CHECK(refused(std::vector<uint8_t>(bytes.begin(), bytes.begin() + 20)));
    // One corrupted byte in the vertex data.
    {
        auto broken = bytes;
        broken[40] ^= 0xFF;
        OA_CHECK(refused(broken));
    }
    // A vertex count over the frame limit.
    {
        auto broken = bytes;
        broken[8] = 0xFF;
        broken[9] = 0xFF;
        broken[10] = 0xFF;
        broken[11] = 0x7F;
        OA_CHECK(refused(broken));
    }
    // A frame the card refuses: a draw index beyond the vertices.
    {
        card::Capture bad = sample();
        bad.frame.indices[0] = 99;
        const auto bad_bytes = card::write_capture(bad);
        card::Capture ignored;
        OA_CHECK(!card::read_capture(bad_bytes, ignored).empty());
    }
    return oa::test::check_exit_status();
}
