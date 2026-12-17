// SPDX-FileCopyrightText: The Open Annihilation Authors; see COPYRIGHT
// SPDX-License-Identifier: GPL-3.0-only

#pragma once

#include "renderer_live_camera.hpp"
#include "renderer_live_scene.hpp"

#include <algorithm>
#include <array>
#include <cstddef>
#include <cstdint>
#include <cstring>
#include <limits>
#include <span>
#include <vector>

namespace oa::app::renderer_live_picking {

/// Returns compact coordinates only for the exact current terrain prefix.
/// Missing coordinates leave picking on its original GPU vertex records.
/// @param scene the complete, successfully built scene
/// @param enabled the match permits the compact-coordinate path
/// @return matching owned coordinates, or an empty span
inline std::span<const renderer_live_scene::GroundCoordinate>
ground_coordinates(const renderer_live_scene::Scene& scene, bool enabled) noexcept {
    const auto count = scene.terrain_vertex_count;
    if (enabled && scene.ground_revision != 0 &&
        scene.ground_points_revision == scene.ground_revision &&
        scene.ground_points.size() == count && count <= scene.vertices.size())
        return scene.ground_points;
    return {};
}

/// Projects a complete block and preserves the ordinary sliver bounds.
/// Coordinate fields have the same exact bits on both source paths.
/// @param vertices the scene's ordinary GPU records
/// @param ground matching compact terrain coordinates, or none
/// @param projection the exact current camera rows
/// @param first the block's first vertex
/// @param end the vertex after the block, within vertices and projected
/// @param[out] projected the scene's screen coordinates and depths
/// @return conservative screen bounds, unbounded for a sliver
inline std::array<float, 4> project_block(
    std::span<const renderer_live_gpu::Vertex> vertices,
    std::span<const renderer_live_scene::GroundCoordinate> ground,
    const renderer_live_camera::Matrix& projection,
    std::size_t first,
    std::size_t end,
    std::span<std::array<float, 3>> projected
) {
    constexpr float none = std::numeric_limits<float>::infinity();
    std::array<float, 4> bounds{none, none, -none, -none};
    bool bounded = true;
    const auto& m = projection;
    const auto project = [&](const auto coordinates) {
        for (std::size_t index = first; index < end; ++index) {
            const auto& vertex = coordinates[index];
            auto& point = projected[index];
            point = {
                m[0] * vertex.x + m[1] * vertex.height + m[2] * vertex.z + m[3],
                m[4] * vertex.x + m[5] * vertex.height + m[6] * vertex.z + m[7],
                m[8] * vertex.x + m[9] * vertex.height + m[10] * vertex.z + m[11]
            };
            if (point[0] < bounds[0])
                bounds[0] = point[0];
            if (point[1] < bounds[1])
                bounds[1] = point[1];
            if (point[0] > bounds[2])
                bounds[2] = point[0];
            if (point[1] > bounds[3])
                bounds[3] = point[1];
            if (index % 3 == 2 && bounded)
                bounded = renderer_live_camera::triangle_hit_bounded(
                    {projected[index - 2], projected[index - 1], point}
                );
        }
    };
    if (!ground.empty() && end <= ground.size())
        project(ground);
    else
        project(vertices);
    return bounded ? bounds : std::array{-none, -none, none, none};
}

/// The frame's vertices after the kept ground, as the last pick projected
/// them: the camera rows, the size of the kept ground and the compact
/// setting they were projected with, and the vertices' bytes. A block is
/// projected from its own vertices alone, so a frame with the same ones
/// projects to the same points and keeps the same block bounds.
struct ProjectedTail {
    renderer_live_camera::Matrix projection{};
    std::size_t ground_vertices{};
    bool compact{};
    bool held{};                     ///< whether a frame has been projected yet
    std::vector<uint8_t> vertices{}; ///< the bytes of the vertices after the ground
};

/// Returns whether `tail` is the vertices `kept` projected, through the same
/// camera rows, after a kept ground of the same size, with the same compact
/// setting. Vertices compare byte for byte, so a change of any bit is found.
///
/// @param kept what the last pick projected
/// @param projection the frame's camera rows
/// @param ground_vertices the frame's kept ground vertices
/// @param compact the frame's compact-coordinate setting
/// @param tail the frame's vertices after the kept ground
/// @return true when every block of them projects exactly as before
template <class VertexLike>
[[nodiscard]] bool projects_alike(
    const ProjectedTail& kept,
    const renderer_live_camera::Matrix& projection,
    std::size_t ground_vertices,
    bool compact,
    std::span<const VertexLike> tail
) noexcept {
    if (!kept.held || kept.projection != projection || kept.ground_vertices != ground_vertices ||
        kept.compact != compact || kept.vertices.size() != tail.size_bytes())
        return false;
    if (tail.empty())
        return true;
    return std::memcmp(kept.vertices.data(), tail.data(), tail.size_bytes()) == 0;
}

/// Keeps `tail` and what it was projected with, for projects_alike.
///
/// @param[in,out] kept the inputs kept, replaced
/// @param projection the frame's camera rows
/// @param ground_vertices the frame's kept ground vertices
/// @param compact the frame's compact-coordinate setting
/// @param tail the frame's vertices after the kept ground
template <class VertexLike>
void keep_projected(
    ProjectedTail& kept,
    const renderer_live_camera::Matrix& projection,
    std::size_t ground_vertices,
    bool compact,
    std::span<const VertexLike> tail
) {
    kept.projection = projection;
    kept.ground_vertices = ground_vertices;
    kept.compact = compact;
    kept.held = true;
    kept.vertices.clear();
    if (tail.empty())
        return;
    const auto* bytes = reinterpret_cast<const uint8_t*>(tail.data());
    kept.vertices.assign(bytes, bytes + tail.size_bytes());
}

/// A run of triangles a pick gave one unit's id to: the first triangle, and
/// the one after the last.
struct UnitSpan {
    std::size_t first{};
    std::size_t end{};
};

/// Clears the unit ids a pick wrote, so that the next pick starts from zero
/// ids everywhere, as a full clear leaves it. Every triangle outside `spans`
/// already holds zero: a pick writes ids only inside their spans, and the
/// terrain's triangles belong to no unit. Spans past the end are cut to it.
///
/// @param triangle_units each triangle's unit, zero for none
/// @param spans the triangles the last pick gave ids to
inline void
clear_unit_ids(std::span<uint16_t> triangle_units, std::span<const UnitSpan> spans) noexcept {
    for (const auto& span : spans) {
        const std::size_t first = std::min(span.first, triangle_units.size());
        const std::size_t end = std::min(span.end, triangle_units.size());
        if (first < end)
            std::fill(
                triangle_units.begin() + static_cast<std::ptrdiff_t>(first),
                triangle_units.begin() + static_cast<std::ptrdiff_t>(end),
                uint16_t{0}
            );
    }
}

} // namespace oa::app::renderer_live_picking
