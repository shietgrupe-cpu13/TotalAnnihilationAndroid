// SPDX-FileCopyrightText: The Open Annihilation Authors; see COPYRIGHT
// SPDX-License-Identifier: GPL-3.0-only

// The capture format (capture.hpp): fixed-width little-endian fields, every
// count checked against the frame limits and the bytes left, and a 64-bit
// FNV-1a checksum of the payload before the manifest and draws are trusted.
#include "oa/app/card/capture.hpp"

#include <bit>
#include <cstring>

namespace oa::app::card {
namespace {

constexpr uint8_t magic[4] = {'O', 'A', 'C', 'F'};
constexpr uint64_t fnv_offset = 0xcbf29ce484222325ULL;
constexpr uint64_t fnv_prime = 0x100000001b3ULL;
/// The least bytes one batch takes: its operation and every field's width.
constexpr std::size_t least_batch_bytes = 1 + 4 + 4 + 1 + 1 + 1 + 1 + 16 + 4 + 4 + 4 + 16 + 4 + 4 + 16 + 16;

uint64_t fold(uint64_t digest, const void* data, std::size_t size) noexcept {
    const auto* bytes = static_cast<const uint8_t*>(data);
    for (std::size_t at = 0; at < size; ++at) {
        digest ^= bytes[at];
        digest *= fnv_prime;
    }
    return digest;
}

class Writer {
public:
    void u8(uint8_t value) { bytes_.push_back(value); }
    void u16(uint16_t value) {
        for (int shift = 0; shift < 16; shift += 8)
            bytes_.push_back(static_cast<uint8_t>(value >> shift));
    }
    void u32(uint32_t value) {
        for (int shift = 0; shift < 32; shift += 8)
            bytes_.push_back(static_cast<uint8_t>(value >> shift));
    }
    void i32(int32_t value) { u32(std::bit_cast<uint32_t>(value)); }
    void f32(float value) { u32(std::bit_cast<uint32_t>(value)); }
    void u64(uint64_t value) {
        for (int shift = 0; shift < 64; shift += 8)
            bytes_.push_back(static_cast<uint8_t>(value >> shift));
    }
    void raw(const void* data, std::size_t size) {
        const auto* bytes = static_cast<const uint8_t*>(data);
        bytes_.insert(bytes_.end(), bytes, bytes + size);
    }
    std::vector<uint8_t> take() { return std::move(bytes_); }

private:
    std::vector<uint8_t> bytes_;
};

class Reader {
public:
    explicit Reader(std::span<const uint8_t> bytes) : bytes_(bytes) {}

    bool u8(uint8_t& value) {
        if (left() < 1)
            return false;
        value = bytes_[at_++];
        return true;
    }
    bool u16(uint16_t& value) {
        uint32_t wide{};
        if (!u32(wide) || wide > 0xFFFF)
            return false;
        value = static_cast<uint16_t>(wide);
        return true;
    }
    bool u32(uint32_t& value) {
        if (left() < 4)
            return false;
        value = 0;
        for (int shift = 0; shift < 32; shift += 8)
            value |= static_cast<uint32_t>(bytes_[at_++]) << shift;
        return true;
    }
    bool i32(int32_t& value) {
        uint32_t raw{};
        if (!u32(raw))
            return false;
        value = std::bit_cast<int32_t>(raw);
        return true;
    }
    bool f32(float& value) {
        uint32_t raw{};
        if (!u32(raw))
            return false;
        value = std::bit_cast<float>(raw);
        return true;
    }
    bool u64(uint64_t& value) {
        if (left() < 8)
            return false;
        value = 0;
        for (int shift = 0; shift < 64; shift += 8)
            value |= static_cast<uint64_t>(bytes_[at_++]) << shift;
        return true;
    }
    std::size_t left() const noexcept { return bytes_.size() - at_; }

private:
    std::span<const uint8_t> bytes_;
    std::size_t at_{};
};

void write_batch(Writer& out, const Batch& batch) {
    out.u8(static_cast<uint8_t>(batch.operation));
    out.u32(batch.target.value);
    out.u32(batch.page.value);
    out.u8(batch.level);
    out.u8(static_cast<uint8_t>(batch.blend));
    out.u8(static_cast<uint8_t>(batch.sampling));
    out.u8(batch.scissored ? 1 : 0);
    out.i32(batch.scissor.x);
    out.i32(batch.scissor.y);
    out.i32(batch.scissor.width);
    out.i32(batch.scissor.height);
    out.u32(batch.first_index);
    out.u32(batch.index_count);
    out.u32(batch.source.value);
    out.i32(batch.destination.x);
    out.i32(batch.destination.y);
    out.i32(batch.destination.width);
    out.i32(batch.destination.height);
    out.f32(batch.shift_x);
    out.f32(batch.shift_y);
    out.i32(batch.source_part.x);
    out.i32(batch.source_part.y);
    out.i32(batch.source_part.width);
    out.i32(batch.source_part.height);
    for (const float channel : {batch.colour.red, batch.colour.green, batch.colour.blue, batch.colour.alpha})
        out.f32(channel);
}

bool read_batch(Reader& in, Batch& batch) {
    uint8_t operation{};
    uint8_t blend{};
    uint8_t sampling{};
    uint8_t scissored{};
    if (!in.u8(operation) || !in.u32(batch.target.value) || !in.u32(batch.page.value) ||
        !in.u8(batch.level) || !in.u8(blend) || !in.u8(sampling) || !in.u8(scissored) ||
        !in.i32(batch.scissor.x) || !in.i32(batch.scissor.y) || !in.i32(batch.scissor.width) ||
        !in.i32(batch.scissor.height) || !in.u32(batch.first_index) || !in.u32(batch.index_count) ||
        !in.u32(batch.source.value) || !in.i32(batch.destination.x) ||
        !in.i32(batch.destination.y) || !in.i32(batch.destination.width) ||
        !in.i32(batch.destination.height) || !in.f32(batch.shift_x) || !in.f32(batch.shift_y) ||
        !in.i32(batch.source_part.x) || !in.i32(batch.source_part.y) ||
        !in.i32(batch.source_part.width) || !in.i32(batch.source_part.height) ||
        !in.f32(batch.colour.red) || !in.f32(batch.colour.green) || !in.f32(batch.colour.blue) ||
        !in.f32(batch.colour.alpha))
        return false;
    batch.operation = static_cast<Operation>(operation);
    batch.blend = static_cast<Blend>(blend);
    batch.sampling = static_cast<Sampling>(sampling);
    batch.scissored = scissored != 0;
    return true;
}

void write_frame(Writer& out, const CardFrame& frame) {
    for (const Vertex& vertex : frame.vertices) {
        out.f32(vertex.x);
        out.f32(vertex.y);
        for (const float channel : {vertex.colour.red, vertex.colour.green, vertex.colour.blue, vertex.colour.alpha})
            out.f32(channel);
        out.f32(vertex.u);
        out.f32(vertex.v);
    }
    for (const Index index : frame.indices)
        out.u32(index);
    for (const Batch& batch : frame.batches)
        write_batch(out, batch);
}

void write_manifest(Writer& out, const CaptureManifest& manifest) {
    for (const CapturePage& page : manifest.pages) {
        out.u32(page.handle.value);
        out.u32(page.edge);
        out.u8(page.levels);
    }
    for (const CaptureTarget& target : manifest.targets) {
        out.u32(target.handle.value);
        out.u32(target.width);
        out.u32(target.height);
        out.u32(target.factor);
    }
}

std::string check_manifest(const CaptureManifest& manifest) {
    for (const CapturePage& page : manifest.pages) {
        if (page.handle.value == 0)
            return "a page entry names no page";
        if (page.edge == 0 || page.edge > largest_page_edge)
            return "a page edge is beyond the page limit";
        if (page.levels == 0 || page.levels > most_page_levels)
            return "a page's levels are beyond the page limit";
    }
    for (const CaptureTarget& target : manifest.targets) {
        if (target.handle.value == 0)
            return "a target entry names the final target, which is not listed";
        if (target.width == 0 || target.height == 0 ||
            target.width > largest_target_edge || target.height > largest_target_edge)
            return "a target is beyond the target limit";
        if (target.factor == 0 || target.factor > largest_supersampling_factor ||
            (target.factor & (target.factor - 1)) != 0)
            return "a target's factor is not a power of two from 1 to the largest";
    }
    return "";
}

} // namespace

uint64_t frame_digest(const CardFrame& frame) noexcept {
    Writer out;
    write_frame(out, frame);
    const auto bytes = out.take();
    return fold(fnv_offset, bytes.data(), bytes.size());
}

uint64_t manifest_digest(const CaptureManifest& manifest) noexcept {
    Writer out;
    write_manifest(out, manifest);
    const auto bytes = out.take();
    return fold(fnv_offset, bytes.data(), bytes.size());
}

std::vector<uint8_t> write_capture(const Capture& capture) {
    Writer out;
    out.raw(magic, sizeof magic);
    out.u16(capture_version);
    out.u16(0);
    out.u32(static_cast<uint32_t>(capture.frame.vertices.size()));
    out.u32(static_cast<uint32_t>(capture.frame.indices.size()));
    out.u32(static_cast<uint32_t>(capture.frame.batches.size()));
    out.u32(static_cast<uint32_t>(capture.manifest.pages.size()));
    out.u32(static_cast<uint32_t>(capture.manifest.targets.size()));
    write_frame(out, capture.frame);
    write_manifest(out, capture.manifest);
    const auto payload = out.take();
    const uint64_t checksum = fold(fnv_offset, payload.data(), payload.size());
    Writer whole;
    whole.raw(payload.data(), payload.size());
    whole.u64(checksum);
    return whole.take();
}

std::string read_capture(std::span<const uint8_t> bytes, Capture& capture) {
    constexpr std::size_t header_bytes = 8 + 4 * 5;
    constexpr std::size_t checksum_bytes = 8;
    if (bytes.size() < header_bytes + checksum_bytes)
        return "the capture is too short to hold its header and checksum";
    if (std::memcmp(bytes.data(), magic, sizeof magic) != 0)
        return "the capture does not start with the card capture magic";
    Reader in(bytes);
    uint8_t skipped{};
    uint16_t version{};
    uint16_t reserved{};
    for (int at = 0; at < 4; ++at)
        in.u8(skipped);
    if (!in.u16(version) || !in.u16(reserved))
        return "the capture header is cut short";
    if (version != capture_version)
        return "the capture is version " + std::to_string(version) + ", not " +
               std::to_string(capture_version);
    uint32_t vertex_count{};
    uint32_t index_count{};
    uint32_t batch_count{};
    uint32_t page_count{};
    uint32_t target_count{};
    if (!in.u32(vertex_count) || !in.u32(index_count) || !in.u32(batch_count) ||
        !in.u32(page_count) || !in.u32(target_count))
        return "the capture counts are cut short";
    if (vertex_count > most_frame_vertices)
        return "the capture holds more vertices than a frame may";
    if (index_count > most_frame_indices)
        return "the capture holds more indices than a frame may";
    if (batch_count > most_frame_batches)
        return "the capture holds more batches than a frame may";
    const std::size_t needed = header_bytes +
                              std::size_t{vertex_count} * 8 * sizeof(float) +
                              std::size_t{index_count} * sizeof(uint32_t) +
                              std::size_t{batch_count} * least_batch_bytes +
                              std::size_t{page_count} * 9 +
                              std::size_t{target_count} * 16 + checksum_bytes;
    if (bytes.size() < needed)
        return "the capture is shorter than its counts say";
    Capture read;
    read.frame.vertices.resize(vertex_count);
    for (Vertex& vertex : read.frame.vertices)
        if (!in.f32(vertex.x) || !in.f32(vertex.y) || !in.f32(vertex.colour.red) ||
            !in.f32(vertex.colour.green) || !in.f32(vertex.colour.blue) ||
            !in.f32(vertex.colour.alpha) || !in.f32(vertex.u) || !in.f32(vertex.v))
            return "a vertex is cut short";
    read.frame.indices.resize(index_count);
    for (Index& index : read.frame.indices)
        if (!in.u32(index))
            return "an index is cut short";
    read.frame.batches.resize(batch_count);
    for (Batch& batch : read.frame.batches)
        if (!read_batch(in, batch))
            return "a batch is cut short";
    read.manifest.pages.resize(page_count);
    for (CapturePage& page : read.manifest.pages)
        if (!in.u32(page.handle.value) || !in.u32(page.edge) || !in.u8(page.levels))
            return "a page entry is cut short";
    read.manifest.targets.resize(target_count);
    for (CaptureTarget& target : read.manifest.targets)
        if (!in.u32(target.handle.value) || !in.u32(target.width) || !in.u32(target.height) ||
            !in.u32(target.factor))
            return "a target entry is cut short";
    uint64_t written{};
    if (!in.u64(written))
        return "the capture's checksum is cut short";
    if (in.left() != 0)
        return "the capture has bytes after its checksum";
    const uint64_t computed = fold(fnv_offset, bytes.data(), bytes.size() - checksum_bytes);
    if (written != computed)
        return "the capture's checksum does not match its contents";
    if (const std::string wrong = check_manifest(read.manifest); !wrong.empty())
        return wrong;
    if (const std::string wrong = check_frame(read.frame); !wrong.empty())
        return wrong;
    capture = std::move(read);
    return "";
}

} // namespace oa::app::card
