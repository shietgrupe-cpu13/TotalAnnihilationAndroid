// SPDX-FileCopyrightText: The Open Annihilation Authors; see COPYRIGHT
// SPDX-License-Identifier: GPL-3.0-only

// A CardFrame captured as bytes and played back: the frame's vertices,
// indices and batches in their order, with the manifest that says what its
// page and target handles stood for, under a version and a checksum. It is
// for benchmarks and golden tests, not for saving a game: it holds no
// pointer, no path and no asset, only the numbers the card was given.
#pragma once

#include "oa/app/card.hpp"

#include <cstdint>
#include <span>
#include <string>
#include <vector>

namespace oa::app::card {

/// The capture format's version, written in every capture and required on
/// playback: a reader refuses a capture of another version.
inline constexpr uint16_t capture_version = 1;

/// What one page handle of a captured frame stood for.
struct CapturePage {
    PageHandle handle{};
    uint32_t edge{};   ///< the edge of level 0, in texels
    uint8_t levels{};  ///< the levels the page holds, level 0 included
};

/// What one render target handle of a captured frame stood for.
struct CaptureTarget {
    TargetHandle handle{};
    uint32_t width{};  ///< pixels across, its factor applied
    uint32_t height{}; ///< pixels down
    uint32_t factor{}; ///< its supersampling factor, 1 to largest_supersampling_factor
};

/// What a capture's handles meant when it was taken: the pages and targets
/// the frame names, in the order they were first made. Values 0 (no page,
/// the frame's final target) are not listed.
struct CaptureManifest {
    std::vector<CapturePage> pages;
    std::vector<CaptureTarget> targets;
};

/// One captured frame and the manifest of its handles.
struct Capture {
    CardFrame frame;
    CaptureManifest manifest;
};

/// A checksum of a frame's contents, independent of its handles: every
/// vertex, index and batch field folded into an FNV-1a 64-bit digest. Two
/// frames with the same digest drew the same numbers; a golden test keeps it.
///
/// @param frame the frame
/// @return the digest
[[nodiscard]] uint64_t frame_digest(const CardFrame& frame) noexcept;

/// The same digest for the manifest, so a golden test covers the resources
/// as well as the draws.
///
/// @param manifest the manifest
/// @return the digest
[[nodiscard]] uint64_t manifest_digest(const CaptureManifest& manifest) noexcept;

/// Writes a capture as one byte stream: a magic, the version, the counts,
/// the vertices, indices, batches and the manifest, then a 64-bit checksum
/// of everything before it.
///
/// @param capture the frame and manifest
/// @return the bytes, little-endian throughout
[[nodiscard]] std::vector<uint8_t> write_capture(const Capture& capture);

/// Reads a capture back, checking it whole before anything is drawn: the
/// magic, the version, every count against the frame limits and the bytes
/// left, the checksum, and then the frame's own check_frame.
///
/// @param bytes a capture written by write_capture
/// @param[out] capture the frame and manifest read
/// @return what is wrong, empty on success
[[nodiscard]] std::string read_capture(std::span<const uint8_t> bytes, Capture& capture);

} // namespace oa::app::card
