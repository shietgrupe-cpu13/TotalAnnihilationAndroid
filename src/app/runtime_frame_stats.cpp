// SPDX-FileCopyrightText: The Open Annihilation Authors; see COPYRIGHT
// SPDX-License-Identifier: GPL-3.0-only

// The application loop's frames apart from the simulation's ticks: each
// frame's time from the pacer, the rate the loop keeps and its wait, the
// fraction of a tick each frame shows, the resource readout's eases for the
// frame's time, and the "+stats" overlay of frame, tick, draw and present
// times and the latest frames' graph, with its console check.
#include "oa/app/runtime.hpp"
#include "oa/app/hook_call.hpp"
#include "battle_counts.hpp"
#include "device_state.hpp"
#include "frame_stats_panel.hpp"
#include "display_frame_pacing.hpp"
#include "full_presentation.hpp"
#include "graphics_report.hpp"
#include "match_clock.hpp"
#include "match_models.hpp"
#include "pad_state.hpp"
#include "oa/app/enhanced_mode.hpp"
#include "oa/app/extension.hpp"
#include "oa/app/frame_pacing.hpp"
#include "oa/app/match_console.hpp"
#include "oa/data/mod_profile.hpp"
#include "oa/formats/png.hpp"
#include "oa/platform/files.hpp"
#include "oa/platform/render_probe.hpp"
#include "oa/sim/match_runtime/script.hpp"
#include "oa/sim/match_runtime/unit.hpp"
#include "oa/ui/console/console.hpp"
#include "oa/ui/console/game_fields.hpp"
#include "oa/ui/frontend/main_menu.hpp"
#include "oa/ui/gadget_render.hpp"
#include "oa/ui/hud/health_bar.hpp"

#include <SDL3/SDL.h>
#include <algorithm>
#include <array>
#include <cmath>
#include <cstddef>
#include <cstdint>
#include <filesystem>
#include <fstream>
#include <iomanip>
#include <iostream>
#include <stdexcept>
#include <string>
#include <string_view>
#include <tuple>
#include <vector>

namespace oa::app {

namespace console = oa::ui::console;
namespace panel = frame_stats_panel;
using frame_pacing::begin_paced_frame;
using frame_pacing::capped_frame_rate;
using frame_pacing::end_paced_frame;
using frame_pacing::FrameActivity;
using frame_pacing::FrameMeasure;
using frame_pacing::FrameStatsNotes;
using frame_pacing::FrameStatsRowKind;
using frame_pacing::FrameStatsTable;
using frame_pacing::FrameTicks;
using frame_pacing::FrameWait;
using frame_pacing::kInputActivityNs;
using frame_pacing::kNanosecondsPerMillisecond;
using frame_pacing::next_presentation_alpha;
using frame_pacing::note_frame_measure;
using frame_pacing::paced_frame_rate;
using frame_pacing::roll_frame_stats;
using frame_pacing::TimeSeverity;
using frame_pacing::vsync_frame_cap;

namespace {

/// Returns this build's version as the main menu names it after the
/// program's name: "v0.9.4", or "v0.9.4-dev" for a development build.
///
/// @return the version
std::string_view engine_version_text() {
    static const std::string version = [] {
        std::string line = oa::ui::frontend::main_menu_version_text();
        const std::string_view program = oa::ui::frontend::kMainMenuProgramName;
        if (line.size() > program.size() && line.compare(0, program.size(), program) == 0)
            line.erase(0, program.size() + 1);
        return line;
    }();
    return version;
}

/// GUI palette slot of a raised gadget's light top and left edges, the
/// panel's and the graph's.
constexpr auto kLightEdgeSlot = static_cast<uint8_t>(oa::ui::gadget_render::color_slot::light_edge);
/// GUI palette slot of a raised gadget's dark bottom and right edges
/// (black): the panel's outline, and what its and the graph's fills darken
/// toward.
constexpr auto kDarkEdgeSlot = static_cast<uint8_t>(oa::ui::gadget_render::color_slot::dark_edge);
/// GUI palette slot of the table's labels and the units count: a light gray.
constexpr uint8_t kLabelSlot = 20;
/// GUI palette slot of the column names, the notes and a missing measure: a
/// mid gray.
constexpr uint8_t kNoteSlot = 23;
/// GUI palette slot of the rule under the column names: a dark gray.
constexpr uint8_t kRuleSlot = 27;
/// GUI palette slot of the graph's lines at a tick and at the frame's
/// allowance: a neutral gray, apart from every grade's colour.
constexpr uint8_t kGraphLineSlot = 22;
/// How much of the battlefield's light the panel's fill takes away, and how
/// much more the graph's, in 256ths.
constexpr uint32_t kPanelOpacity = panel::kPanelOpacity;
constexpr uint32_t kGraphOpacity = panel::kGraphOpacity;
/// How strongly the graph's line at a tick shows over the graph, in 256ths.
constexpr uint32_t kTickLineOpacity = 176;
/// How strongly the dots of its line at the frame's allowance show, in
/// 256ths: fainter than the tick's.
constexpr uint32_t kAllowanceLineOpacity = 144;
/// How strongly the cell behind a time over a tick shows its red, in 256ths.
constexpr uint32_t kOverTickCellOpacity = 96;
/// Rows a match label font's line keeps under its glyphs
/// (oa::formats::fnt::line_height).
constexpr int kLineGapRows = 2;
// Over its default span the graph shows a frame a column at the loop's
// default rate; a longer span keeps each column's longest frame.
static_assert(frame_pacing::kFrameGraphColumnsPerSecond == kDefaultMaxFramesPerSecond);
/// Times a second of frame time the resource readout eases toward the
/// stores: once a frame at the loop's default rate, as it eased once a draw.
constexpr uint64_t kReadoutEasesPerSecond = kDefaultMaxFramesPerSecond;
/// The most eases one frame takes; a longer gap since the last starts afresh
/// with one.
constexpr uint64_t kMostReadoutEases = 8;

/// The window the "+stats" console check sees the whole panel at.
constexpr int kWholeWidth = 1280;
constexpr int kWholeHeight = 720; ///< its height

/// Writes a frame the "+stats" console check drew as a PNG file.
///
/// @param path the file
/// @param frame the frame
void write_stats_png(const fs::path& path, const renderer::Surface& frame) {
    std::vector<uint8_t> file;
    const oa::formats::png::Header header{
        frame.width, frame.height, 8, oa::formats::png::ColorType::rgb, {}
    };
    std::error_code ignored;
    fs::create_directories(path.parent_path(), ignored);
    if (!oa::formats::png::write(oa::formats::png::Image{header, {}, frame.rgb}, &file))
        throw std::runtime_error(
            "console check: cannot encode " + oa::platform::path_to_utf8(path)
        );
    std::ofstream output(path, std::ios::binary | std::ios::trunc);
    output.write(
        reinterpret_cast<const char*>(file.data()), static_cast<std::streamsize>(file.size())
    );
    if (!output)
        throw std::runtime_error("console check: cannot write " + oa::platform::path_to_utf8(path));
}

/// Tells whether an event comes from the player's keyboard, pointer, touch or controller.
///
/// @param event the event
/// @return true for input
bool input_event(const SDL_Event& event) {
    switch (event.type) {
    case SDL_EVENT_KEY_DOWN:
    case SDL_EVENT_KEY_UP:
    case SDL_EVENT_TEXT_INPUT:
    case SDL_EVENT_MOUSE_MOTION:
    case SDL_EVENT_MOUSE_BUTTON_DOWN:
    case SDL_EVENT_MOUSE_BUTTON_UP:
    case SDL_EVENT_MOUSE_WHEEL:
    case SDL_EVENT_FINGER_DOWN:
    case SDL_EVENT_FINGER_UP:
    case SDL_EVENT_FINGER_MOTION:
    case SDL_EVENT_FINGER_CANCELED:
#if SDL_VERSION_ATLEAST(3, 4, 0)
    case SDL_EVENT_PINCH_BEGIN:
    case SDL_EVENT_PINCH_UPDATE:
    case SDL_EVENT_PINCH_END:
#endif
    case SDL_EVENT_GAMEPAD_AXIS_MOTION:
    case SDL_EVENT_GAMEPAD_BUTTON_DOWN:
    case SDL_EVENT_GAMEPAD_BUTTON_UP:
    case SDL_EVENT_GAMEPAD_TOUCHPAD_DOWN:
    case SDL_EVENT_GAMEPAD_TOUCHPAD_MOTION:
    case SDL_EVENT_GAMEPAD_TOUCHPAD_UP:
        return true;
    // A gyro's readings come while the pad lies still: no input.
    case SDL_EVENT_GAMEPAD_SENSOR_UPDATE:
        return false;
    default:
        return false;
    }
}

/// The font the panel's texts are measured in.
struct LabelFont {
    const oa::formats::fnt::Font* font{}; ///< the match label font
};

/// Measures a text in the match label font, for the panel's layout.
///
/// @param context the LabelFont
/// @param text the text
/// @return source pixels
int label_width(void* context, std::string_view text) {
    return static_cast<int>(
        oa::formats::fnt::measure_text(*static_cast<const LabelFont*>(context)->font, text)
    );
}

#if defined(__ANDROID__)
/// Logs one completed statistics second for Android diagnostics: the shown
/// second's mean and worst frame, work, tick, draw and present times, with
/// what the last frame drew (units and nano-stream build/repair particles),
/// so a TALogs share can attribute slow frames to a system. Written at most
/// once a second, in a match only; nothing is drawn or simulated for it.
///
/// @param window the frame statistics, its shown second complete
/// @param notes the notes for the last frame
/// @param nano_particles nano-stream particles the last frame drew
/// @param upload_bands_changed world-upload bands the last present uploaded
/// @param upload_bands_total world-upload bands in the last present's picture
/// @param upload_total_ns the upload phase's accumulated time, nanoseconds
/// @param present_phase_total_ns the present phase's accumulated time, nanoseconds
/// @param present_draws_total_ns accumulated draws-within-present time, nanoseconds
/// @param present_worlddraw_total_ns accumulated world-draw time, nanoseconds
/// @param present_finish_total_ns accumulated finish-within-present time, nanoseconds
/// @param present_swap_total_ns accumulated SDL_RenderPresent time, nanoseconds
/// @param full_build_total_ns accumulated Full batch-build time, nanoseconds
/// @param full_stage_total_ns accumulated Full stage build time, nanoseconds
/// @param full_exec_total_ns accumulated Full executor time, nanoseconds
/// @param full_effects_total_ns accumulated Full effects time, nanoseconds
/// @param full_build_terrain_total_ns accumulated terrain-append time within the Full build
/// @param full_build_fog_total_ns accumulated fog-append time within the Full build
/// @param full_build_moved_total_ns accumulated moved-art append time within the Full build
/// @param full_build_world_total_ns accumulated painter-quad append time within the Full build
/// @param full_stage_prep_total_ns accumulated stage-prepare time within the Full stage
/// @param full_stage_emit_total_ns accumulated stage-emit time within the Full stage
/// @param full_stage_upload_total_ns accumulated stage-upload time within the Full stage
/// @param full_build_art_total_ns accumulated water art_motion time within the Full build
/// @param full_stage_sprite_total_ns accumulated sprite-emit time within the Full emit
/// @param full_stage_model_total_ns accumulated model-emit time within the Full emit
/// @param full_stage_model_body_total_ns accumulated unit-body time within the model stage
/// @param full_stage_model_shadow_total_ns accumulated shadow time within the model stage
/// @param full_model_batches accumulated model-stage batches
/// @param full_model_polygons model polygons emitted
/// @param full_model_strip_quads model quads drawn as strips
/// @param full_model_lod_models unit draws on reduced body geometry
/// @param full_model_full_models unit draws on the original geometry
/// @param full_stage_water_total_ns accumulated water time within the Full emit
/// @param full_stage_water_surface_total_ns accumulated water-surface time within the Full emit
/// @param full_stage_water_objects_total_ns accumulated water-objects time within the Full emit
/// @param full_water_corners_found surface corners whose depth, wave, fetch and foam
///        were found
/// @param full_water_corners_reused surface corners taken from a neighbouring cell
/// @param full_water_vertices vertices the surface pass appended
/// @param full_water_corners_not_shown surface corners outside sight
/// @param full_water_cells_skipped surface cells left before their corner loop
/// @param enhanced_mode whether Enhanced Mode is on for this match
/// @param lighter_far_units whether Lighter far units is on
/// @param asked_renderer the asked renderer as its enum value (0 Software, 1 Hardware 2D, 2 Legacy 3D, 3 Full 3D)
/// @param render_scale_percent the Render scale setting's percent (100, 85 or 70)
/// @param executor_draw_calls the card executor's cumulative draw calls
/// @param executor_target_switches the card executor's cumulative target switches
/// @param executor_triangles the card executor's cumulative triangles
/// @param executor_merged_batches the card executor's cumulative batches run in a
///        previous batch's geometry call
/// @param executor_clip_changes the card executor's cumulative scissor changes
/// @param executor_blend_changes the card executor's cumulative blend changes
/// @param executor_sampling_changes the card executor's cumulative sampling changes
/// @param magnified whether the last present magnified (zoom above 1)
/// @param zoom_x100 the last present's zoom times 100
/// @param now_ns the steady clock, nanoseconds
void log_frame_stats_second(
    const frame_pacing::FrameStatsWindow& window,
    const frame_pacing::FrameStatsNotes& notes,
    uint32_t nano_particles,
    uint32_t upload_bands_changed,
    uint32_t upload_bands_total,
    uint64_t upload_total_ns,
    uint64_t present_phase_total_ns,
    uint64_t present_draws_total_ns,
    uint64_t present_worlddraw_total_ns,
    uint64_t present_finish_total_ns,
    uint64_t present_swap_total_ns,
    uint64_t full_build_total_ns,
    uint64_t full_stage_total_ns,
    uint64_t full_exec_total_ns,
    uint64_t full_effects_total_ns,
    uint64_t full_build_terrain_total_ns,
    uint64_t full_build_fog_total_ns,
    uint64_t full_build_moved_total_ns,
    uint64_t full_build_world_total_ns,
    uint64_t full_stage_prep_total_ns,
    uint64_t full_stage_emit_total_ns,
    uint64_t full_stage_upload_total_ns,
    uint64_t full_build_art_total_ns,
    uint64_t full_stage_sprite_total_ns,
    uint64_t full_stage_model_total_ns,
    uint64_t full_stage_model_body_total_ns,
    uint64_t full_stage_model_shadow_total_ns,
    uint64_t full_model_batches,
    uint64_t full_model_polygons,
    uint64_t full_model_strip_quads,
    uint64_t full_model_lod_models,
    uint64_t full_model_full_models,
    uint64_t full_stage_water_total_ns,
    uint64_t full_stage_water_surface_total_ns,
    uint64_t full_stage_water_objects_total_ns,
    uint64_t full_water_corners_found,
    uint64_t full_water_corners_reused,
    uint64_t full_water_vertices,
    uint64_t full_water_corners_not_shown,
    uint64_t full_water_cells_skipped,
    uint64_t terrain_cache_hits,
    uint64_t terrain_cache_misses,
    uint64_t terrain_cache_copied_bytes,
    uint64_t sprite_page_misses,
    uint64_t sprite_fog_pieces,
    uint64_t sprite_fog_batches,
    uint64_t sprite_batches,
    bool enhanced_mode,
    bool lighter_far_units,
    int asked_renderer,
    int render_scale_percent,
    uint64_t executor_draw_calls,
    uint64_t executor_target_switches,
    uint64_t executor_triangles,
    uint64_t executor_merged_batches,
    uint64_t executor_clip_changes,
    uint64_t executor_blend_changes,
    uint64_t executor_sampling_changes,
    bool magnified,
    uint32_t zoom_x100,
    uint64_t now_ns
) {
    using MeasureSpread = frame_pacing::MeasureSpread;
    const auto mean_ms = [](const MeasureSpread& spread) {
        return spread.count == 0
            ? 0.0
            : static_cast<double>(spread.total_ns) / spread.count /
                  static_cast<double>(frame_pacing::kNanosecondsPerMillisecond);
    };
    const auto max_ms = [](const MeasureSpread& spread) {
        return static_cast<double>(spread.most_ns) /
            static_cast<double>(frame_pacing::kNanosecondsPerMillisecond);
    };
    static uint64_t first_ns = 0;
    if (first_ns == 0)
        first_ns = now_ns;
    const auto& shown = window.shown;
    const auto& frame = shown[static_cast<size_t>(frame_pacing::FrameMeasure::frame)];
    const auto& work = shown[static_cast<size_t>(frame_pacing::FrameMeasure::work)];
    const auto& tick = shown[static_cast<size_t>(frame_pacing::FrameMeasure::tick)];
    const auto& draw = shown[static_cast<size_t>(frame_pacing::FrameMeasure::draw)];
    const auto& present = shown[static_cast<size_t>(frame_pacing::FrameMeasure::present)];
    const double fps = window.shown_span_ns == 0
        ? 0.0
        : static_cast<double>(frame.count) *
              static_cast<double>(frame_pacing::kNanosecondsPerSecond) /
              static_cast<double>(window.shown_span_ns);
    // The phases are accumulated over the run, so this second's share is
    // the delta since the last line, per shown frame. The first line has
    // no delta to take.
    static uint64_t previous_upload_ns = 0;
    static uint64_t previous_present_phase_ns = 0;
    static uint64_t previous_present_draws_ns = 0;
    static uint64_t previous_present_worlddraw_ns = 0;
    static uint64_t previous_present_finish_ns = 0;
    static uint64_t previous_present_swap_ns = 0;
    static uint64_t previous_full_build_ns = 0;
    static uint64_t previous_full_stage_ns = 0;
    static uint64_t previous_full_exec_ns = 0;
    static uint64_t previous_full_effects_ns = 0;
    static uint64_t previous_full_build_terrain_ns = 0;
    static uint64_t previous_full_build_fog_ns = 0;
    static uint64_t previous_full_build_moved_ns = 0;
    static uint64_t previous_full_build_world_ns = 0;
    static uint64_t previous_full_stage_prep_ns = 0;
    static uint64_t previous_full_stage_emit_ns = 0;
    static uint64_t previous_full_stage_upload_ns = 0;
    static uint64_t previous_full_build_art_ns = 0;
    static uint64_t previous_full_stage_sprite_ns = 0;
    static uint64_t previous_full_stage_model_ns = 0;
    static uint64_t previous_full_stage_model_body_ns = 0;
    static uint64_t previous_full_stage_model_shadow_ns = 0;
    static uint64_t previous_full_model_batches = 0;
    static uint64_t previous_full_stage_water_ns = 0;
    static uint64_t previous_full_stage_water_surface_ns = 0;
    static uint64_t previous_full_stage_water_objects_ns = 0;
    static uint64_t previous_water_corners_found = 0;
    static uint64_t previous_water_corners_reused = 0;
    static uint64_t previous_water_vertices = 0;
    static uint64_t previous_water_corners_not_shown = 0;
    static uint64_t previous_water_cells_skipped = 0;
    static uint64_t previous_model_polygons = 0;
    static uint64_t previous_model_strip_quads = 0;
    static uint64_t previous_model_lod_models = 0;
    static uint64_t previous_model_full_models = 0;
    static uint64_t previous_terrain_cache_hits = 0;
    static uint64_t previous_terrain_cache_misses = 0;
    static uint64_t previous_terrain_cache_copied_bytes = 0;
    static uint64_t previous_sprite_page_misses = 0;
    static uint64_t previous_sprite_fog_pieces = 0;
    static uint64_t previous_sprite_fog_batches = 0;
    static uint64_t previous_sprite_batches = 0;
    static uint64_t previous_executor_calls = 0;
    static uint64_t previous_executor_switches = 0;
    static uint64_t previous_executor_triangles = 0;
    static uint64_t previous_executor_merged = 0;
    static uint64_t previous_executor_clip_changes = 0;
    static uint64_t previous_executor_blend_changes = 0;
    static uint64_t previous_executor_sampling_changes = 0;
    static bool previous_phases_known = false;
    const auto phase_delta_ms = [&](uint64_t total_ns, uint64_t& previous_ns) {
        double ms = 0.0;
        if (previous_phases_known && frame.count != 0 && total_ns >= previous_ns)
            ms = static_cast<double>(total_ns - previous_ns) / frame.count /
                static_cast<double>(frame_pacing::kNanosecondsPerMillisecond);
        previous_ns = total_ns;
        return ms;
    };
    const double upload_ms = phase_delta_ms(upload_total_ns, previous_upload_ns);
    const double present_phase_ms =
        phase_delta_ms(present_phase_total_ns, previous_present_phase_ns);
    const double present_draws_ms =
        phase_delta_ms(present_draws_total_ns, previous_present_draws_ns);
    const double present_worlddraw_ms =
        phase_delta_ms(present_worlddraw_total_ns, previous_present_worlddraw_ns);
    const double present_finish_ms =
        phase_delta_ms(present_finish_total_ns, previous_present_finish_ns);
    const double present_swap_ms =
        phase_delta_ms(present_swap_total_ns, previous_present_swap_ns);
    const double full_build_ms = phase_delta_ms(full_build_total_ns, previous_full_build_ns);
    const double full_stage_ms = phase_delta_ms(full_stage_total_ns, previous_full_stage_ns);
    const double full_exec_ms = phase_delta_ms(full_exec_total_ns, previous_full_exec_ns);
    const double full_effects_ms =
        phase_delta_ms(full_effects_total_ns, previous_full_effects_ns);
    const double full_build_terrain_ms =
        phase_delta_ms(full_build_terrain_total_ns, previous_full_build_terrain_ns);
    const double full_build_fog_ms =
        phase_delta_ms(full_build_fog_total_ns, previous_full_build_fog_ns);
    const double full_build_moved_ms =
        phase_delta_ms(full_build_moved_total_ns, previous_full_build_moved_ns);
    const double full_build_world_ms =
        phase_delta_ms(full_build_world_total_ns, previous_full_build_world_ns);
    const double full_stage_prep_ms =
        phase_delta_ms(full_stage_prep_total_ns, previous_full_stage_prep_ns);
    const double full_stage_emit_ms =
        phase_delta_ms(full_stage_emit_total_ns, previous_full_stage_emit_ns);
    const double full_stage_upload_ms =
        phase_delta_ms(full_stage_upload_total_ns, previous_full_stage_upload_ns);
    const double full_build_art_ms =
        phase_delta_ms(full_build_art_total_ns, previous_full_build_art_ns);
    const double full_stage_sprite_ms =
        phase_delta_ms(full_stage_sprite_total_ns, previous_full_stage_sprite_ns);
    const double full_stage_model_ms =
        phase_delta_ms(full_stage_model_total_ns, previous_full_stage_model_ns);
    const double full_stage_model_body_ms =
        phase_delta_ms(full_stage_model_body_total_ns, previous_full_stage_model_body_ns);
    const double full_stage_model_shadow_ms =
        phase_delta_ms(full_stage_model_shadow_total_ns, previous_full_stage_model_shadow_ns);
    const double full_stage_water_ms =
        phase_delta_ms(full_stage_water_total_ns, previous_full_stage_water_ns);
    const double full_stage_water_surface_ms =
        phase_delta_ms(full_stage_water_surface_total_ns, previous_full_stage_water_surface_ns);
    const double full_stage_water_objects_ms =
        phase_delta_ms(full_stage_water_objects_total_ns, previous_full_stage_water_objects_ns);
    // What the frame spends outside the measured work: pacing sleep, and the
    // part of present not in its draws, finish or swap.
    const double idle_ms = std::max(
        0.0,
        mean_ms(frame) - mean_ms(tick) - mean_ms(draw) - mean_ms(present) - upload_ms
    );
    const double present_gap_ms = std::max(
        0.0, mean_ms(present) - present_draws_ms - present_finish_ms - present_swap_ms
    );
    const auto counter_delta = [&](uint64_t total, uint64_t& previous) {
        const uint64_t delta = previous_phases_known && total >= previous ? total - previous : 0;
        previous = total;
        return delta;
    };
    const uint64_t terrain_cache_hit_count =
        counter_delta(terrain_cache_hits, previous_terrain_cache_hits);
    const uint64_t terrain_cache_miss_count =
        counter_delta(terrain_cache_misses, previous_terrain_cache_misses);
    const uint64_t terrain_cache_copied_kib =
        counter_delta(terrain_cache_copied_bytes, previous_terrain_cache_copied_bytes) / 1024U;
    const uint64_t sprite_page_miss_count =
        counter_delta(sprite_page_misses, previous_sprite_page_misses);
    const uint64_t sprite_fog_piece_count =
        counter_delta(sprite_fog_pieces, previous_sprite_fog_pieces);
    const uint64_t sprite_fog_batch_count =
        counter_delta(sprite_fog_batches, previous_sprite_fog_batches);
    const uint64_t sprite_batch_count = counter_delta(sprite_batches, previous_sprite_batches);
    const uint64_t model_batch_count = counter_delta(full_model_batches, previous_full_model_batches);
    const uint64_t water_corner_found_count =
        counter_delta(full_water_corners_found, previous_water_corners_found);
    const uint64_t water_corner_reused_count =
        counter_delta(full_water_corners_reused, previous_water_corners_reused);
    const uint64_t water_vertex_count = counter_delta(full_water_vertices, previous_water_vertices);
    const uint64_t water_not_shown_count =
        counter_delta(full_water_corners_not_shown, previous_water_corners_not_shown);
    const uint64_t water_cells_skipped_count =
        counter_delta(full_water_cells_skipped, previous_water_cells_skipped);
    const uint64_t model_polygon_count =
        counter_delta(full_model_polygons, previous_model_polygons);
    const uint64_t model_strip_count =
        counter_delta(full_model_strip_quads, previous_model_strip_quads);
    const uint64_t model_lod_count =
        counter_delta(full_model_lod_models, previous_model_lod_models);
    const uint64_t model_full_count =
        counter_delta(full_model_full_models, previous_model_full_models);
    const uint64_t executor_calls =
        previous_phases_known && executor_draw_calls >= previous_executor_calls
        ? executor_draw_calls - previous_executor_calls
        : 0;
    const uint64_t executor_switches =
        previous_phases_known && executor_target_switches >= previous_executor_switches
        ? executor_target_switches - previous_executor_switches
        : 0;
    const uint64_t executor_triangle_count =
        counter_delta(executor_triangles, previous_executor_triangles);
    const uint64_t executor_merged_count =
        counter_delta(executor_merged_batches, previous_executor_merged);
    const uint64_t executor_clip_count =
        counter_delta(executor_clip_changes, previous_executor_clip_changes);
    const uint64_t executor_blend_count =
        counter_delta(executor_blend_changes, previous_executor_blend_changes);
    const uint64_t executor_sampling_count =
        counter_delta(executor_sampling_changes, previous_executor_sampling_changes);
    // Per shown frame, so the gate reads directly as draw calls a frame.
    const uint64_t frames_shown = frame.count != 0 ? frame.count : 1;
    const uint64_t executor_calls_per_frame = executor_calls / frames_shown;
    const uint64_t executor_switches_per_frame = executor_switches / frames_shown;
    previous_executor_calls = executor_draw_calls;
    previous_executor_switches = executor_target_switches;
    previous_phases_known = true;
    std::cout << graphics_log_prefix << "frame stats t_ms="
              << (now_ns - first_ns) / frame_pacing::kNanosecondsPerMillisecond << " fps="
              << std::fixed << std::setprecision(1) << fps << std::setprecision(2)
              << " frame_ms=" << mean_ms(frame) << '/' << max_ms(frame)
              << " idle_ms=" << idle_ms
              << " work_ms=" << mean_ms(work) << '/' << max_ms(work) << " tick_ms=" << mean_ms(tick)
              << '/' << max_ms(tick) << " draw_ms=" << mean_ms(draw) << '/' << max_ms(draw)
              << " present_ms=" << mean_ms(present) << '/' << max_ms(present)
              << " upload_ms=" << upload_ms << " present_phase_ms=" << present_phase_ms
              << " pdraw_ms=" << present_draws_ms << " wdraw_ms=" << present_worlddraw_ms
              << " pfinish_ms=" << present_finish_ms
              << " swap_ms=" << present_swap_ms
              << " pgap_ms=" << present_gap_ms
              << " fbuild_ms=" << full_build_ms << " fstage_ms=" << full_stage_ms
              << " fexec_ms=" << full_exec_ms << " ffx_ms=" << full_effects_ms
              << " fbterr_ms=" << full_build_terrain_ms << " fbfog_ms=" << full_build_fog_ms
              << " fbmov_ms=" << full_build_moved_ms << " fbworld_ms=" << full_build_world_ms
              << " fbc_hit=" << terrain_cache_hit_count
              << " fbc_miss=" << terrain_cache_miss_count
              << " fbc_kb=" << terrain_cache_copied_kib
              << " ssmiss=" << sprite_page_miss_count
              << " ssfogp=" << sprite_fog_piece_count
              << " ssfogb=" << sprite_fog_batch_count
              << " ssbatch=" << sprite_batch_count
              << " stprep_ms=" << full_stage_prep_ms << " stemit_ms=" << full_stage_emit_ms
              << " stupl_ms=" << full_stage_upload_ms
              << " fbart_ms=" << full_build_art_ms << " stspr_ms=" << full_stage_sprite_ms
              << " stmod_ms=" << full_stage_model_ms
              << " stmodb_ms=" << full_stage_model_body_ms
              << " stmods_ms=" << full_stage_model_shadow_ms
              << " smbatch=" << model_batch_count
              << " smpoly=" << model_polygon_count
              << " smstrip=" << model_strip_count
              << " smbld=" << model_lod_count
              << " smfull=" << model_full_count
              << " stwt_ms=" << full_stage_water_ms
              << " stwts_ms=" << full_stage_water_surface_ms
              << " stwto_ms=" << full_stage_water_objects_ms
              << " stwcf=" << water_corner_found_count
              << " stwcr=" << water_corner_reused_count
              << " stwv=" << water_vertex_count
              << " stwcn=" << water_not_shown_count
              << " stwsk=" << water_cells_skipped_count
              << " enh=" << (enhanced_mode ? 1 : 0) << " light=" << (lighter_far_units ? 1 : 0)
              << " rend=" << asked_renderer << " rscale=" << render_scale_percent
              << " ecalls=" << executor_calls_per_frame
              << " eswitch=" << executor_switches_per_frame
              << " etris=" << executor_triangle_count
              << " emerge=" << executor_merged_count
              << " eclip=" << executor_clip_count
              << " eblend=" << executor_blend_count
              << " esamp=" << executor_sampling_count
              << " up_bands=" << upload_bands_changed << '/' << upload_bands_total
              << " mag=" << (magnified ? 1 : 0) << " zoom100=" << zoom_x100
              << " units_drawn=" << notes.units_drawn << " nano=" << nano_particles
              << " paced=" << notes.paced_frames_per_second << " units=" << notes.units << '\n'
              << std::flush;
}
#endif

} // namespace

float Runtime::presentation_alpha() const noexcept {
    return presentation_alpha_;
}

void Runtime::set_presentation_alpha(float alpha) noexcept {
    presentation_alpha_ = std::clamp(alpha, 0.0F, 1.0F);
}

uint64_t Runtime::frame_clock_ns() const {
    return frame_run_clock_ns_ ? *frame_run_clock_ns_ : frame_pacing::steady_now_ns();
}

void Runtime::begin_loop_frame() {
    const uint64_t now = frame_pacing::steady_now_ns();
    // The frame that ends now, and the samples of the one that starts, are
    // graded against the rate and the wait chosen as the last frame ended.
    frame_stats_.allowance_ns =
        frame_pacing::frame_allowance_ns(frame_stats_notes().paced_frames_per_second, frame_wait_);
    frame_time_ns_ = begin_paced_frame(frame_pacer_, frame_clock_ns());
    loop_frame_time_ = true;
    // The statistics are drawn from the shown second whenever they are
    // drawn, so whether this frame ended a second does not matter here.
    const bool second_rolled = roll_frame_stats(frame_stats_, now);
    std::ignore = second_rolled;
#if defined(__ANDROID__)
    if (second_rolled && match_) {
        const auto phase_total = [](int64_t total_ns) {
            return total_ns > 0 ? static_cast<uint64_t>(total_ns) : uint64_t{0};
        };
        log_frame_stats_second(
            frame_stats_,
            frame_stats_notes(),
            frame_draws_.nano_particles,
            last_upload_bands_changed_,
            last_upload_bands_total_,
            phase_total(phase_times_.upload),
            phase_total(phase_times_.present),
            phase_total(phase_times_.present_draws),
            phase_total(phase_times_.present_worlddraw),
            phase_total(phase_times_.present_finish),
            phase_total(phase_times_.present_swap),
            phase_total(phase_times_.full_build),
            phase_total(phase_times_.full_stage),
            phase_total(phase_times_.full_exec),
            phase_total(phase_times_.full_effects),
            phase_total(phase_times_.full_build_terrain),
            phase_total(phase_times_.full_build_fog),
            phase_total(phase_times_.full_build_moved),
            phase_total(phase_times_.full_build_world),
            phase_total(phase_times_.full_stage_prep),
            phase_total(phase_times_.full_stage_emit),
            phase_total(phase_times_.full_stage_upload),
            phase_total(phase_times_.full_build_art),
            phase_total(phase_times_.full_stage_sprite),
            phase_total(phase_times_.full_stage_model),
            phase_total(phase_times_.full_stage_model_body),
            phase_total(phase_times_.full_stage_model_shadow),
            phase_total(phase_times_.full_model_batches),
            phase_total(phase_times_.full_model_polygons),
            phase_total(phase_times_.full_model_strip_quads),
            phase_total(phase_times_.full_model_lod_models),
            phase_total(phase_times_.full_model_full_models),
            phase_total(phase_times_.full_stage_water),
            phase_total(phase_times_.full_stage_water_surface),
            phase_total(phase_times_.full_stage_water_objects),
            phase_total(phase_times_.full_water_corners_found),
            phase_total(phase_times_.full_water_corners_reused),
            phase_total(phase_times_.full_water_vertices),
            phase_total(phase_times_.full_water_corners_not_shown),
            phase_total(phase_times_.full_water_cells_skipped),
            full_ ? full_->terrain_cache_hits : uint64_t{0},
            full_ ? full_->terrain_cache_misses : uint64_t{0},
            full_ ? full_->terrain_cache_copied_bytes : uint64_t{0},
            full_ ? full_->sprite_page_misses : uint64_t{0},
            full_ ? full_->sprite_fog_pieces : uint64_t{0},
            full_ ? full_->sprite_fog_batches : uint64_t{0},
            full_ ? full_->sprite_batches : uint64_t{0},
            engine_settings().enhanced_mode,
            engine_settings().lighter_far_units,
            static_cast<int>(asked_renderer()),
            render_scale_percent(engine_settings().render_scale),
            full_ ? full_->executor.counts().draw_calls : uint64_t{0},
            full_ ? full_->executor.counts().target_switches : uint64_t{0},
            full_ ? full_->executor.counts().triangles : uint64_t{0},
            full_ ? full_->executor.counts().batches_merged : uint64_t{0},
            full_ ? full_->executor.counts().clip_changes : uint64_t{0},
            full_ ? full_->executor.counts().blend_changes : uint64_t{0},
            full_ ? full_->executor.counts().sampling_changes : uint64_t{0},
            last_present_magnified_,
            last_present_zoom_x100_,
            now
        );
    }
#endif
    // A gap of a second or more (the loop waited for the window's focus) is
    // no frame's time.
    if (previous_loop_frame_start_ns_ != 0 && now > previous_loop_frame_start_ns_ &&
        now - previous_loop_frame_start_ns_ < frame_pacing::kNanosecondsPerSecond)
        note_frame_measure(frame_stats_, FrameMeasure::frame, now - previous_loop_frame_start_ns_);
    previous_loop_frame_start_ns_ = now;
    loop_frame_start_ns_ = now;
}

void Runtime::take_frame_time() {
    if (loop_frame_time_)
        loop_frame_time_ = false;
    else
        frame_time_ns_ = frame_clock_ns();
    count_readout_eases();
}

void Runtime::count_readout_eases() {
    readout_eases_.reset();
    // A check's fixed clock eases once a draw, as every draw did.
    if (options_.fixed_clock && !frame_run_clock_ns_)
        return;
    const uint64_t period = frame_pacing::kNanosecondsPerSecond / kReadoutEasesPerSecond;
    if (!readout_clock_ns_ || frame_time_ns_ < *readout_clock_ns_ ||
        frame_time_ns_ - *readout_clock_ns_ > kMostReadoutEases * period) {
        readout_clock_ns_ = frame_time_ns_;
        readout_eases_ = 1;
        return;
    }
    const uint64_t due = (frame_time_ns_ - *readout_clock_ns_) / period;
    *readout_clock_ns_ += due * period;
    readout_eases_ = static_cast<uint32_t>(due);
}

uint32_t Runtime::take_readout_eases() {
    const uint32_t eases = readout_eases_.value_or(1);
    readout_eases_.reset();
    return eases;
}

uint32_t Runtime::frame_clock_milliseconds() const {
    if (options_.fixed_clock && !frame_run_clock_ns_)
        return clock_milliseconds();
    // The low 32 bits of the milliseconds, as clock_milliseconds() keeps them.
    return static_cast<uint32_t>(frame_time_ns_ / kNanosecondsPerMillisecond);
}

void Runtime::step_match_frame() {
    // Photo mode's freeze and slow hold the clock here, and a slow pace
    // grants the ticks it owes, before a stepped clock returns. Snapping
    // each held frame keeps Run, and leaving, from catching the held time up.
    if (photo_clock_held()) {
        grant_photo_slow_ticks();
        snap_held_clock();
    }
    // A stepped clock draws this frame and does not take wall-clock time.
    // The ticks it runs were granted earlier in the frame. Snapping the
    // clock's reading keeps a return to the wall clock from catching up
    // the time the clock was held, and leaves the tick and the adaptation
    // where they are. A run that never asks does not take this branch.
    if (stepped_clock_holds()) {
        const uint32_t ticks_before = match_timing_.tick;
        snap_held_clock();
        present_frame_between_ticks(false, ticks_before);
        place_tracking_camera();
        return;
    }
    bool stepped = match_clock_steps();
    const uint32_t ticks_before = match_timing_.tick;
    const uint32_t now_ms = frame_clock_milliseconds();
    // On the loop's clock, a clock set past the frame's time during the
    // frame (a load, a screenshot or a film frame sets it to the moment it
    // ends) steps from there on the next frame, so the time it left out
    // stays out; a reading that has turned over to 0 steps, as in 3.1c. A
    // check's fixed clock steps as it always has.
    const bool behind = clock_reading_behind(
        oa::base::game_loop::scaled_clock(now_ms, match_clock_scale()), match_timing_.previous_clock
    );
    const bool fixed = options_.fixed_clock && !frame_run_clock_ns_;
    if (stepped && !fixed && behind)
        stepped = false;
    if (stepped)
        advance_match_clock(now_ms);
    else if (match_ && (current_extension_state() & extension_state::replay) != 0)
        call_hook_or_report<&Extension::replay_hold>(
            extension_, hook_error_report(), *this, now_ms
        );
    present_frame_between_ticks(stepped, ticks_before);
    place_tracking_camera();
}

void Runtime::present_frame_between_ticks(bool stepped, uint32_t ticks_before) {
    FrameTicks ticks{};
    ticks.owed = stepped ? match_timing_.pending_steps : 0;
    // A jump back leaves the tick behind the one this frame started on. The picture shows no
    // ticks across that jump; play only ever moves the tick forward.
    ticks.ran = match_timing_.tick >= ticks_before ? match_timing_.tick - ticks_before : 0;
    // A check's fixed clock draws whole ticks, as before frames were drawn
    // between them; a --frame-rate run's clock does not. Smooth motion Off
    // draws whole ticks too, as the game drew them: the frames between two
    // ticks repeat the latest tick's picture, at the same frame rate.
    bool whole =
        !stepped || !match_ || (options_.fixed_clock && !frame_run_clock_ns_) || !smooth_motion();
    if (match_) {
        const oa::Game& game = match_->state().game;
        // A film frame is saved as drawn, and shows the whole tick.
        const bool film_frame = game.capture_enabled > 0 && game.capture_rate > 0 &&
                                game.next_capture_tick <= game.tick;
        whole = whole || (game.sim_run_flags & console::kSimRunPaused) != 0 || film_frame;
    }
    ticks.whole = whole;
    // Frames one a clock unit: the loop paced at the tick rate, or a
    // --frame-rate run at it.
    const uint32_t frames_per_second =
        frame_run_clock_ns_ ? frame_run_frames_per_second_ : frame_pacer_.frames_per_second;
    ticks.unit_frames = frames_per_second == frame_pacing::kTicksPerSecond;
    presentation_alpha_ =
        next_presentation_alpha(tick_presentation_, match_timing_, ticks, frame_time_ns_);
}

void Runtime::pace_next_frame(bool& running) {
    const uint64_t now = frame_pacing::steady_now_ns();
    if (now > loop_frame_start_ns_)
        note_frame_measure(frame_stats_, FrameMeasure::work, now - loop_frame_start_ns_);
    FrameActivity activity{};
    // Photo mode's slow pace draws at the play rate. Frozen, and a replay
    // whose pause is on, stay at the idle rate, as the game menu does. The
    // menu has no match, so the pause bit is read only while one is open.
    const bool paused =
        match_ != nullptr && (match_->state().game.sim_run_flags & console::kSimRunPaused) != 0;
    activity.match_advancing = !paused && (match_clock_steps() || photo_slow_speed() != 0);
    activity.camera_moving = camera_moved_;
    // A finger resting on the screen, or a pad's button, stick or trackpad
    // held, is a held button: hold timers, ghost drags and auto-scroll need
    // the full rate.
    activity.input_recent = (last_input_ns_ != 0 && now - last_input_ns_ < kInputActivityNs) ||
                            device_state::buttons_held() != 0 || touch_finger_count() != 0 ||
                            PadAccess::input_held(*this);
    activity.unattended = options_.unattended;
    paced_frames_per_second_ = paced_frame_rate(options_.max_frames_per_second, activity);
    const auto cadence = frame_pacing::display_frame_cadence(
        frame_presentation().full_display_cadence, vertical_sync_in_effect_
    );
    // Vertical sync bounds presentation. Enhanced matches keep the full
    // display rate; the ordinary cadence stays just below it.
    if (vertical_sync_in_effect_)
        paced_frames_per_second_ = capped_frame_rate(
            paced_frames_per_second_, vsync_frame_cap(display_refresh_rate(), cadence)
        );
    const bool idle = !activity.match_advancing && !activity.camera_moving &&
                      !activity.input_recent && !activity.unattended;
    // A remote-controlled run, and a run that asked to keep going while the
    // window is inactive, still draws at the idle rate, but it does not park
    // in the event wait. A click that arrives while the thread is inside that
    // wait is not taken until the window is in front again.
    const bool stay_awake = options_.remote_controlled || keep_running_while_inactive_;
    frame_wait_ =
        idle && sdl_.window != nullptr && !stay_awake ? FrameWait::idle : FrameWait::precise;
    const uint64_t wait =
        end_paced_frame(frame_pacer_, frame_clock_ns(), paced_frames_per_second_, cadence);
    if (wait == 0)
        return;
    if (frame_wait_ == FrameWait::idle) {
        // An idle wait ends early when an event comes, so the pointer and
        // the keys answer at once; the frame that follows starts a new run.
        SDL_Event event{};
        const auto timeout_ms = static_cast<int32_t>(
            (wait + kNanosecondsPerMillisecond - 1) / kNanosecondsPerMillisecond
        );
        if (SDL_WaitEventTimeout(&event, timeout_ms))
            dispatch_event(event, running);
        return;
    }
    // A frame at the full rate waits to the nanosecond, sleeping first and
    // spinning the last moment, so that frames stay evenly spaced on every
    // platform's timer; an idle wait above sleeps only.
    SDL_DelayPrecise(wait);
}

void Runtime::note_input_activity(const SDL_Event& event) {
    if (input_event(event))
        last_input_ns_ = frame_pacing::steady_now_ns();
}

void Runtime::show_frame_stats(bool shown) {
    frame_stats_shown_ = shown;
}

frame_pacing::FrameStatsRenderer Runtime::frame_stats_renderer() {
    frame_pacing::FrameStatsRenderer renderer{};
    renderer.tier = frame_stats_renderer_name();
    // The full tier's anti-aliasing, where the world target draws it: the
    // samples a pixel, across by down.
    constexpr std::string_view twice = "2x2";
    constexpr std::string_view four_times = "4x4";
    constexpr std::string_view eight_times = "8x8";
    constexpr std::string_view sixteen_times = "16x16";
    const uint32_t supersample = full_supersample();
    renderer.anti_aliasing = supersample == 2    ? twice
                             : supersample == 4  ? four_times
                             : supersample == 8  ? eight_times
                             : supersample == 16 ? sixteen_times
                                                 : "";
    renderer.driver = renderer_driver_;
    renderer.adapter = renderer_adapter_;
    // The full tier's pages holding as much as they may, which leaves out of
    // a frame what it needs past them.
    if (full_presentation() && full_->page_memory_full)
        renderer.limit = "sprite memory full";
    // The graphics device the turned view draws on, which may be on another
    // adapter than the window's renderer: named when it opens, and again
    // only when another takes its place.
    if (SDL_GPUDevice* const device = turned_view_device(); device != turned_named_device_) {
        turned_named_device_ = device;
        turned_driver_.clear();
        turned_adapter_.clear();
        if (device != nullptr) {
            const char* driver = SDL_GetGPUDeviceDriver(device);
            turned_driver_ = driver != nullptr ? driver : "";
            turned_adapter_ =
                stats_device_adapter_name(oa::platform::render_probe::gpu_device_adapter(device));
        }
    }
    renderer.turned_device = turned_named_device_ != nullptr;
    renderer.turned_driver = turned_driver_;
    renderer.turned_adapter = turned_adapter_;
    // The adapters' memory, the turned device's where it is another adapter
    // than the window's: one adapter's memory is the same whichever of the
    // two reads it, and two interfaces may name one adapter differently.
    renderer.memory = frame_stats_census_.memory;
    if (renderer.turned_device &&
        (!renderer.memory.shown || !frame_pacing::same_adapter(turned_adapter_, renderer_adapter_)))
        renderer.turned_memory = frame_stats_census_.turned_memory;
    return renderer;
}

std::string_view Runtime::frame_stats_renderer_name() const noexcept {
    // The renderer that draws now, by its name on the Graphics page.
    return oa::ui::engine_settings::renderer_info(active_renderer()).caption;
}

frame_pacing::FrameStatsGame Runtime::frame_stats_game() const {
    frame_pacing::FrameStatsGame game{};
    game.enhanced_revision = enhanced_mode_choice(*this).revision;
    game.engine_version = engine_version_text();
    if (const auto* mod = options_.mod_profile.get(); mod != nullptr) {
        game.mod_name = mod->name;
        game.mod_version = mod->version;
    }
    return game;
}

void Runtime::take_frame_stats_census() {
    // Taken again as the statistics start another second, so that the
    // frames of one second, and the two drawings of one frame a check
    // compares, show the same figures.
    auto& census = frame_stats_census_;
    if (census.taken && census.match == match_.get() &&
        census.second_ns == frame_stats_.measuring_since_ns)
        return;
    census = {};
    census.taken = true;
    census.second_ns = frame_stats_.measuring_since_ns;
    census.match = match_.get();
    namespace probe = oa::platform::render_probe;
    // The Software renderer draws on the processor: its window renderer's
    // adapter, where it has one, only uploads.
    if (accelerated_presentation() && sdl_.renderer != nullptr) {
        const probe::VideoMemory read = probe::renderer_video_memory(sdl_.renderer);
        census.memory = {read.read, read.used, read.available, read.unified};
    }
    if (SDL_GPUDevice* const device = turned_view_device(); device != nullptr) {
        const probe::VideoMemory read = probe::gpu_device_video_memory(device);
        census.turned_memory = {read.read, read.used, read.available, read.unified};
    }
    if (!match_)
        return;
    // In a game played with other machines, the count holds to what the
    // player may know, unless Developer Mode is on: the player's own units
    // and the others' the player is shown. A replay, and a match against
    // the computer, count every unit.
    const uint32_t state = current_extension_state();
    census.units_others = !developer_mode() && (state & extension_state::shared_match) != 0 &&
                          (state & extension_state::replay) == 0;
    const uint8_t viewer = match_view_player();
    const oa::World& world = match_->state();
    census.units =
        battle_counts::count_known_units(world, census.units_others, viewer, [&](uint32_t slot) {
            return match_->unit_shown(viewer, static_cast<uint16_t>(slot));
        });
    // The scripts as the match ticks them: each typed unit whose type runs
    // one, with the threads its interpreter runs.
    for (uint32_t slot = 1; slot < world.unit_slot_count; ++slot) {
        auto& spawned = match_->spawn_slot(slot);
        if (spawned.unit == nullptr ||
            !(spawned.unit->record.type_index && spawned.unit->script_present))
            continue;
        ++census.scripted_units;
        if (auto* instance = match_->instance(static_cast<uint16_t>(slot));
            instance != nullptr && instance->script() != nullptr)
            census.script_threads += static_cast<uint32_t>(instance->script()->vm().active_count());
    }
}

frame_pacing::FrameStatsDisplay Runtime::frame_stats_display() const {
    frame_pacing::FrameStatsDisplay display{};
    display.frame_width = match_layout_.width;
    display.frame_height = match_layout_.height;
    // The picture the battlefield is drawn into: the card's world target
    // where the Full tier draws through one, else the scene the frame draws.
    if (full_presentation() && full_->world_target_factor != 0 && full_->world_target_width != 0) {
        display.target_width = static_cast<int32_t>(full_->world_target_width);
        display.target_height = static_cast<int32_t>(full_->world_target_height);
    } else {
        const WorldScaling scaling = world_scaling();
        display.target_width = scaling.scene_width;
        display.target_height = scaling.scene_height;
    }
    if (sdl_.window == nullptr)
        return display;
    const SDL_WindowFlags flags = SDL_GetWindowFlags(sdl_.window);
    display.screen = (flags & SDL_WINDOW_FULLSCREEN) == 0 ? frame_pacing::FrameStatsScreen::window
                     : SDL_GetWindowFullscreenMode(sdl_.window) != nullptr
                         ? frame_pacing::FrameStatsScreen::exclusive
                         : frame_pacing::FrameStatsScreen::full_screen;
    if (const SDL_DisplayMode* mode =
            SDL_GetCurrentDisplayMode(SDL_GetDisplayForWindow(sdl_.window));
        mode != nullptr) {
        display.mode_width = mode->w;
        display.mode_height = mode->h;
        display.refresh_rate = mode->refresh_rate;
    }
    display.display_scale = SDL_GetWindowDisplayScale(sdl_.window);
    return display;
}

FrameStatsNotes Runtime::frame_stats_notes() const {
    FrameStatsNotes notes{};
    notes.max_frames_per_second = options_.max_frames_per_second;
    // Before the loop has paced a frame (a check's frames), the full rate.
    notes.paced_frames_per_second =
        frame_pacer_.started ? paced_frames_per_second_ : options_.max_frames_per_second;
    notes.units_drawn = frame_draws_.units_drawn;
    notes.units_between_ticks = frame_draws_.units_between_ticks;
    notes.units_as_dots = frame_draws_.units_as_dots;
    if (const MatchModels* models = drawn_match_models(); models != nullptr) {
        notes.model_bytes = models->bridge.pixels.capacity() + models->bridge.baseline.capacity();
        notes.model_budget = models->bridge.byte_budget;
    }
    notes.units = frame_stats_census_.units;
    notes.units_others = frame_stats_census_.units_others;
    notes.scripted_units = frame_stats_census_.scripted_units;
    notes.script_threads = frame_stats_census_.script_threads;
    return notes;
}

void Runtime::draw_frame_stats() {
    draw_battle_counts();
    frame_stats_place_.reset();
    if (!frame_stats_shown_ || !match_)
        return;
    // The panel is laid out for the game's font.
    const PanelText panel(*this);
    const oa::formats::fnt::Font* font = match_label_font();
    if (font == nullptr)
        return;
    ensure_ui_colors();
    take_frame_stats_census();
    const FrameStatsTable whole = frame_pacing::frame_stats_table(
        frame_stats_,
        frame_stats_notes(),
        frame_stats_renderer(),
        frame_stats_display(),
        frame_stats_game()
    );
    LabelFont label_font{font};
    panel::TextWidthHooks measure{};
    measure.context = &label_font;
    measure.width = label_width;
    // Laid out for the rows the table has, the turned view's device's and
    // the adapters' memory among them while they show, and fitted to the
    // battlefield's bottom right quarter, with detail left out where the
    // whole panel fits at no scale.
    const auto fit = panel::fit_panel(
        frame_pacing::frame_stats_widest_table(whole.shape),
        measure,
        static_cast<int>(oa::formats::fnt::line_height(*font)),
        match_layout_,
        hud_text_scale()
    );
    const FrameStatsTable table = frame_pacing::leave_out_detail(whole, fit.left_out);
    const auto& layout = fit.layout;
    const auto& placed = fit.place;
    const int scale = placed.scale;
    const int left = placed.panel.x;
    const int top = placed.panel.y;
    const bool graph_shown = layout.graph.width > 0;
    FrameStatsPlace place{};
    place.panel = placed.panel;
    if (graph_shown)
        place.graph = {
            left + layout.graph.x * scale,
            top + layout.graph.y * scale,
            layout.graph.width * scale,
            layout.graph.height * scale
        };
    place.scale = scale;
    place.left_out = fit.left_out;
    for (std::size_t column = 0; column < place.value_right.size(); ++column)
        place.value_right[column] = left + layout.value_right[column] * scale;
    for (std::size_t row = 0; row < table.row_count; ++row)
        place.row_top[row] = top + layout.row_y[row] * scale;
    frame_stats_place_ = place;

    auto& target = paint_target();
    const auto at = canvas_paint(left, top);
    // A rectangle in canvas pixels from the panel's corner. In the Full
    // tier the card draws a blend over the battlefield as its quad, since
    // the panel is painted on the overlay canvas.
    const auto fill = [&](int x, int y, int w, int h, uint8_t slot, uint32_t opacity) {
        if (opacity < renderer::blend_opaque &&
            paint_world_blend(at.x + x, at.y + y, w, h, ui_color_rgb(slot), opacity))
            return;
        renderer::blend_rect(target, at.x + x, at.y + y, w, h, ui_color_rgb(slot), opacity);
    };
    // A run of an edge, in source pixels from the panel's corner.
    const auto edge_run = [&](int x, int y, int w, int h, uint8_t slot) {
        fill(x * scale, y * scale, w * scale, h * scale, slot, renderer::blend_opaque);
    };
    // The panel: the battlefield darkened under it, a black outline, and
    // inside it the raised edge of a 3.1c gadget, light at the top and left
    // and dark at the bottom and right, the two meeting on the diagonal at
    // the corners.
    static_assert(panel::kBevel == 2);
    const int panel_width = layout.width;
    const int panel_height = layout.height;
    fill(0, 0, placed.panel.width, placed.panel.height, kDarkEdgeSlot, kPanelOpacity);
    edge_run(0, 0, panel_width, 1, kDarkEdgeSlot);
    edge_run(0, 1, 1, panel_height - 1, kDarkEdgeSlot);
    edge_run(panel_width - 1, 1, 1, panel_height - 1, kDarkEdgeSlot);
    edge_run(1, panel_height - 1, panel_width - 2, 1, kDarkEdgeSlot);
    edge_run(1, 1, panel_width - 2, 1, kLightEdgeSlot);
    edge_run(1, 2, 1, panel_height - 3, kLightEdgeSlot);
    edge_run(panel_width - 2, 2, 1, panel_height - 3, kDarkEdgeSlot);
    edge_run(2, panel_height - 2, panel_width - 4, 1, kDarkEdgeSlot);

    if (graph_shown) {
        // The graph: a darker well in a 3.1c gadget's one-pixel sunken edge,
        // dark at the top and left and light at the bottom and right; behind
        // the bars, a line at a tick and a fainter dotted one at the frame's
        // allowance; and a bar for each column of the latest frames, the newest
        // at the right, capped in white where it stops at the graph's top.
        static_assert(panel::kGraphEdge == 1);
        const int frame_left = layout.graph.x - 1;
        const int frame_top = layout.graph.y - 1;
        const int frame_right = layout.graph.x + layout.graph.width;
        const int frame_bottom = layout.graph.y + layout.graph.height;
        fill(
            frame_left * scale,
            frame_top * scale,
            (frame_right - frame_left + 1) * scale,
            (frame_bottom - frame_top + 1) * scale,
            kDarkEdgeSlot,
            kGraphOpacity
        );
        edge_run(frame_left, frame_top, frame_right - frame_left + 1, 1, kDarkEdgeSlot);
        edge_run(frame_left, frame_top, 1, frame_bottom - frame_top + 1, kDarkEdgeSlot);
        edge_run(frame_right, frame_top + 1, 1, frame_bottom - frame_top, kLightEdgeSlot);
        edge_run(frame_left + 1, frame_bottom, frame_right - frame_left, 1, kLightEdgeSlot);
        const int graph_x = layout.graph.x * scale;
        const int graph_width = layout.graph.width * scale;
        const int floor_y = (layout.graph.y + layout.graph.height) * scale;
        const auto line_y = [&](uint64_t ns) { return floor_y - panel::line_rise(ns) * scale; };
        fill(
            graph_x,
            line_y(frame_pacing::kTickBudgetNs),
            graph_width,
            scale,
            kGraphLineSlot,
            kTickLineOpacity
        );
        const uint64_t allowance = frame_stats_.allowance_ns;
        if (allowance < frame_pacing::kTickBudgetNs)
            for (int x = 0; x < graph_width; x += panel::kDotPitch * scale)
                fill(
                    graph_x + x,
                    line_y(allowance),
                    scale,
                    scale,
                    kGraphLineSlot,
                    kAllowanceLineOpacity
                );
        const int bar = panel::kBarWidth * scale;
        const std::size_t columns = std::min(
            frame_pacing::kFrameGraphColumns,
            static_cast<std::size_t>(layout.graph.width / panel::kBarWidth)
        );
        for (std::size_t age = 0; age < columns; ++age) {
            const auto column = frame_pacing::frame_history_column(frame_stats_.history, age);
            if (column.severity == TimeSeverity::none)
                continue;
            const int rise = panel::bar_height(column.frame_ns) * scale;
            const int x = graph_x + graph_width - static_cast<int>(age + 1) * bar;
            fill(
                x,
                floor_y - rise,
                bar,
                rise,
                panel::severity_slot(column.severity, kNoteSlot),
                renderer::blend_opaque
            );
            if (column.frame_ns >= panel::kGraphTopNs)
                fill(
                    x,
                    floor_y - rise,
                    bar,
                    scale,
                    static_cast<uint8_t>(kUiColorText),
                    renderer::blend_opaque
                );
        }
    }

    // The table: at the top right the game mode in a light gray and the
    // build's version in a mid gray, with the mod at the left; each
    // section's name in a mid gray over a rule, and over the timings the
    // column names and the graph's span; labels in a light gray; values
    // right-aligned in their columns, each time and an adapter's memory in
    // its grade's colour and one over a tick on a red cell as well; notes
    // after them.
    const auto text = [&](int x, int y, std::string_view view, uint8_t slot) {
        if (!view.empty())
            paint_text(*font, at.x + x, at.y + y, view, ui_color_rgb(slot), scale);
    };
    const int glyph_rows = layout.row_height - kLineGapRows;
    for (std::size_t index = 0; index < table.row_count; ++index) {
        const auto& row = table.rows[index];
        const int row_y = layout.row_y[index];
        if (row.kind == FrameStatsRowKind::mode) {
            const auto fit_mode = panel::fit_mode_row(row, measure, layout);
            text(
                layout.label_x * scale,
                row_y * scale,
                row.note.view().substr(0, fit_mode.note_bytes),
                kNoteSlot
            );
            text(
                fit_mode.mode_x * scale,
                row_y * scale,
                row.label.view().substr(0, fit_mode.mode_bytes),
                kLabelSlot
            );
            text(
                fit_mode.version_x * scale,
                row_y * scale,
                row.values[frame_pacing::kFrameStatsMostColumn].view().substr(
                    0, fit_mode.version_bytes
                ),
                kNoteSlot
            );
            continue;
        }
        if (frame_pacing::runs_on(row.kind)) {
            // The renderer's names, the turned view's device's, the
            // display's and the draw target's, cut where they would pass
            // the panel.
            const auto fit_row = panel::fit_run_on_row(row, measure, layout);
            text(
                layout.label_x * scale,
                row_y * scale,
                row.label.view().substr(0, fit_row.label_bytes),
                kLabelSlot
            );
            text(
                fit_row.note_x * scale,
                row_y * scale,
                row.note.view().substr(fit_row.note_start, fit_row.note_bytes),
                kNoteSlot
            );
            continue;
        }
        const bool heading = row.kind == FrameStatsRowKind::heading;
        if (heading && layout.rule_y[index] >= 0)
            edge_run(layout.label_x, layout.rule_y[index], layout.rule_width, 1, kRuleSlot);
        text(
            layout.label_x * scale,
            row_y * scale,
            row.label.view(),
            heading ? kNoteSlot : kLabelSlot
        );
        const uint8_t ungraded = row.kind == FrameStatsRowKind::count ? kLabelSlot : kNoteSlot;
        for (std::size_t column = 0; column < row.values.size(); ++column) {
            const auto& value = row.values[column];
            const auto view = value.view();
            if (view.empty())
                continue;
            const int value_left = layout.value_right[column] - label_width(&label_font, view);
            if (value.severity == TimeSeverity::over_tick)
                fill(
                    (value_left - panel::kCellMargin) * scale,
                    row_y * scale,
                    (layout.value_right[column] - value_left + panel::kCellMargin) * scale,
                    glyph_rows * scale,
                    panel::severity_slot(value.severity, kNoteSlot),
                    kOverTickCellOpacity
                );
            text(
                value_left * scale,
                row_y * scale,
                view,
                heading ? kNoteSlot : panel::severity_slot(value.severity, ungraded)
            );
        }
        text(layout.note_x[index] * scale, row_y * scale, row.note.view(), kNoteSlot);
    }
}

void Runtime::check_console_stats(const std::function<void(const char*)>& enter_line) {
    if (options_.showcase != Showcase::skirmish_battle || options_.stage_file.empty()) {
        const uint32_t ran = console::console_execute(
            match_console(), "BattleCounts 1", console::command_class::option
        );
        if ((ran & console::command_class::option) == 0 ||
            (ran & console::command_class::private_echo) == 0 || battle_counts_shown_)
            throw std::runtime_error(
                "console check: BattleCounts was not a private option confined to a staged battle"
            );
    }
    oa::Game& game = match_->state().game;
    // The echoed lines stay out of the compared frames.
    const auto capture = [&] {
        oa::sim::messages::clear_messages(game);
        render_match_surface();
        return surface_;
    };
    const auto pixel = [](const renderer::Surface& frame, int x, int y) {
        const auto at =
            (static_cast<std::size_t>(y) * frame.width + static_cast<std::size_t>(x)) * 3U;
        return std::array<uint8_t, 3>{frame.rgb[at], frame.rgb[at + 1], frame.rgb[at + 2]};
    };
    const auto changed = [](const renderer::Surface& a, const renderer::Surface& b) {
        std::size_t count = 0;
        for (std::size_t at = 0; at + 2 < a.rgb.size() && at + 2 < b.rgb.size(); at += 3)
            count += a.rgb[at] != b.rgb[at] || a.rgb[at + 1] != b.rgb[at + 1] ||
                             a.rgb[at + 2] != b.rgb[at + 2]
                         ? 1
                         : 0;
        return count;
    };
    // A colour blended over a pixel, as the drawing blends it.
    const auto blend_over =
        [](std::array<uint8_t, 3> under, std::array<uint8_t, 3> color, uint32_t opacity) {
            renderer::Surface one{1, 1, {}};
            one.rgb.assign(under.begin(), under.end());
            renderer::blend_rect(one, 0, 0, 1, 1, color, opacity);
            return std::array<uint8_t, 3>{one.rgb[0], one.rgb[1], one.rgb[2]};
        };
    // The panel is checked at 1280x720, where it shows whole, then at
    // 640x480, where it leaves its graph out; the window's own layout comes
    // back at the end.
    const auto saved_layout = match_layout_;
    match_layout_ = lay_out_match(kWholeWidth, kWholeHeight);
    show_frame_stats(false);
    auto before = capture();
    // An option: it runs without the passphrase and echoes to this machine
    // alone.
    const auto flags = console::console_flags(game);
    console::set_console_flags(
        game, static_cast<uint16_t>(flags & ~console::console_flag::developer)
    );
    enter_line("+stats");
    console::set_console_flags(game, flags);
    if (!frame_stats_shown_)
        throw std::runtime_error("console check: +stats did not show the frame statistics");
    const uint32_t ran =
        console::console_execute(match_console(), "Stats 1", console::command_class::option);
    if ((ran & console::command_class::option) == 0 ||
        (ran & console::command_class::private_echo) == 0 || !frame_stats_shown_)
        throw std::runtime_error("console check: Stats is not an option echoed to this machine");

    // At every window size, the panel and its inset fit the battlefield's
    // bottom right quarter, with every shape of its table: whole at the
    // HUD's text scale where they can, 2 from 2560x1440; whole at scale 1
    // from 960x720 while at most one adapter's memory shows; and at 640x480
    // without the graph.
    const oa::formats::fnt::Font* font = match_label_font();
    if (font == nullptr)
        throw std::runtime_error("console check: +stats has no font to lay its panel out in");
    LabelFont label_font{font};
    const panel::TextWidthHooks measure{&label_font, label_width};
    const int row_height = static_cast<int>(oa::formats::fnt::line_height(*font));

    struct WindowScale {
        int width{};       ///< the window's width, pixels
        int height{};      ///< its height, pixels
        int panel_scale{}; ///< the panel's scale there; 0 for any that fits
        bool whole{};      ///< the panel leaves nothing out there with one adapter
        bool graph{true};  ///< the panel keeps its graph there
    };

    constexpr std::array kWindows{
        WindowScale{640, 480, 1, false, false},
        WindowScale{800, 600, 1, false, false},
        WindowScale{960, 720, 1, true},
        WindowScale{1024, 768, 1, true},
        WindowScale{kWholeWidth, kWholeHeight, 1, true},
        WindowScale{1280, 960, 1, true},
        WindowScale{1280, 1024, 1, true},
        WindowScale{1600, 900, 1, true},
        WindowScale{1920, 1080, 1, true},
        WindowScale{2560, 1440, 2, true},
        WindowScale{3840, 2160, 2, true},
    };
    constexpr std::array kShapes{
        frame_pacing::FrameStatsShape{},
        frame_pacing::FrameStatsShape{true, false, false},
        frame_pacing::FrameStatsShape{true, true, false},
        frame_pacing::FrameStatsShape{true, true, true},
    };
    const auto inside = [](const oa::ui::display_layout::Rect& box,
                           const oa::ui::display_layout::Rect& area) {
        return box.x >= area.x && box.y >= area.y && box.x + box.width <= area.x + area.width &&
               box.y + box.height <= area.y + area.height;
    };
    for (const auto& window : kWindows)
        for (const auto& shape : kShapes) {
            const auto match =
                oa::ui::display_layout::make_match_layout(window.width, window.height);
            // The HUD's text scale there, as hud_text_scale() reads it.
            const int text_scale = std::max(1, static_cast<int>(std::lround(match.scale)));
            const auto fit = panel::fit_panel(
                frame_pacing::frame_stats_widest_table(shape),
                measure,
                row_height,
                match,
                text_scale
            );
            const bool one_adapter = !shape.turned_memory;
            const bool graph =
                frame_pacing::detail_shown(frame_pacing::FrameStatsDetail::graph, fit.left_out);
            if (!inside(fit.place.panel, panel::battlefield_quarter(match)) ||
                fit.place.scale < 1 || fit.place.scale > text_scale ||
                (window.panel_scale != 0 && fit.place.scale != window.panel_scale) ||
                (one_adapter && window.whole && fit.left_out != 0) ||
                (window.graph ? one_adapter && !graph : graph) ||
                graph != (fit.layout.graph.width > 0))
                throw std::runtime_error(
                    "console check: +stats at " + std::to_string(window.width) + "x" +
                    std::to_string(window.height) + " placed its panel at scale " +
                    std::to_string(fit.place.scale) + " with " + std::to_string(fit.left_out) +
                    " kinds of detail left out, outside the battlefield's bottom right quarter "
                    "or not as laid down"
                );
        }

    // The panel sits kInset in from the battlefield's bottom right corner,
    // inside the battlefield's bottom right quarter, and nothing outside the
    // panel changes.
    const auto light = ui_color_rgb(kLightEdgeSlot);
    const auto dark = ui_color_rgb(kDarkEdgeSlot);
    const auto check_panel = [&](const renderer::Surface& shown, const char* state) {
        const std::string what = std::string("console check: +stats ") + state + " at " +
                                 std::to_string(match_layout_.width) + "x" +
                                 std::to_string(match_layout_.height);
        const auto quarter = panel::battlefield_quarter(match_layout_);
        if (!frame_stats_place_)
            throw std::runtime_error(what + " noted no place for its panel");
        const auto& place = *frame_stats_place_;
        const auto& box = place.panel;
        if (!inside(box, quarter) ||
            box.x + box.width + panel::kInset * place.scale !=
                match_layout_.battlefield_x() + match_layout_.battlefield_width() ||
            box.y + box.height + panel::kInset * place.scale != match_layout_.bottom_bar_y())
            throw std::runtime_error(
                what + " placed its panel other than at its inset in the bottom right quarter"
            );
        std::size_t outside = 0;
        for (std::size_t at = 0; at + 2 < shown.rgb.size() && at + 2 < before.rgb.size(); at += 3) {
            const auto index = at / 3;
            const auto x = static_cast<int>(index % shown.width);
            const auto y = static_cast<int>(index / shown.width);
            const bool differs = shown.rgb[at] != before.rgb[at] ||
                                 shown.rgb[at + 1] != before.rgb[at + 1] ||
                                 shown.rgb[at + 2] != before.rgb[at + 2];
            if (differs && !inside({x, y, 1, 1}, box))
                ++outside;
        }
        const auto drawn = changed(before, shown);
        if (drawn < kTextMinPixels || outside != 0)
            throw std::runtime_error(
                what + " changed " + std::to_string(drawn) + " pixels, " + std::to_string(outside) +
                " outside its panel"
            );
        // A black outline; inside it a raised edge, light at the top and
        // left, dark at the bottom and right; inside that, the battlefield
        // darkened by the panel's fill.
        const int middle_x = box.x + box.width / 2;
        const int middle_y = box.y + box.height / 2;
        const int ring = place.scale;
        if (pixel(shown, middle_x, box.y) != dark || pixel(shown, box.x, middle_y) != dark ||
            pixel(shown, middle_x, box.y + ring) != light ||
            pixel(shown, box.x + ring, middle_y) != light ||
            pixel(shown, middle_x, box.y + box.height - 1 - ring) != dark ||
            pixel(shown, box.x + box.width - 1 - ring, middle_y) != dark)
            throw std::runtime_error(what + " drew its panel without its outline and raised edge");
        const int padding_x = box.x + panel::kBevel * place.scale;
        if (pixel(shown, padding_x, middle_y) !=
            blend_over(pixel(before, padding_x, middle_y), dark, kPanelOpacity))
            throw std::runtime_error(what + " did not darken the battlefield under its panel");
        // The graph: a sunken edge, light at the bottom, under the table,
        // unless the panel left it out to fit.
        const auto& graph = place.graph;
        if (graph.width == 0 && place.left_out != 0)
            return place;
        if (!inside(graph, box) ||
            pixel(shown, graph.x + graph.width / 2, graph.y + graph.height) != light ||
            pixel(shown, graph.x - 1, graph.y + graph.height / 2) != dark)
            throw std::runtime_error(what + " drew no graph in its panel");
        return place;
    };
    const auto first_place = check_panel(capture(), "shown");
    if (first_place.left_out != 0 || first_place.graph.width == 0)
        throw std::runtime_error(
            "console check: +stats left detail out at " + std::to_string(kWholeWidth) + "x" +
            std::to_string(kWholeHeight)
        );

    // Two seconds of frames, most on time, some over the frame's allowance,
    // some over a tick and some past the graph's top, ending with one just
    // over a tick: the graph shows each column's longest frame at its
    // height and in its grade's colour, the newest at the right, over its
    // lines, and the table shows times of each grade, right-aligned.
    const auto kept = frame_stats_;
    const uint32_t rate = frame_stats_notes().paced_frames_per_second;
    const uint64_t allowance = frame_pacing::frame_allowance_ns(rate, FrameWait::precise);
    const uint64_t on_time = frame_pacing::frame_budget_ns(rate);
    const uint64_t late = (allowance + frame_pacing::kTickBudgetNs) / 2;
    const uint64_t slow = 2 * frame_pacing::kTickBudgetNs;
    const uint64_t last = frame_pacing::kTickBudgetNs + 3 * kNanosecondsPerMillisecond;
    constexpr int kLateEvery = 10;
    constexpr int kSlowEvery = 30;
    constexpr uint64_t kSeconds = 2;
    // Notes the two seconds into the statistics, over the graph's span.
    const auto note_seconds = [&](uint32_t span_seconds) {
        frame_stats_ = {};
        frame_pacing::set_frame_history_seconds(frame_stats_.history, span_seconds);
        frame_stats_.allowance_ns = allowance;
        uint64_t now = 0;
        // The synthetic seconds are read once they are all rolled.
        std::ignore = roll_frame_stats(frame_stats_, now);
        for (int frame = 0; now < kSeconds * frame_pacing::kNanosecondsPerSecond; ++frame) {
            const uint64_t frame_ns = frame % kSlowEvery == kSlowEvery - 1   ? slow
                                      : frame % kLateEvery == kLateEvery - 1 ? late
                                                                             : on_time;
            now += frame_ns;
            note_frame_measure(frame_stats_, FrameMeasure::frame, frame_ns);
            note_frame_measure(frame_stats_, FrameMeasure::work, frame_ns);
            std::ignore = roll_frame_stats(frame_stats_, now);
        }
        note_frame_measure(frame_stats_, FrameMeasure::frame, last);
    };
    note_seconds(frame_pacing::kDefaultFrameGraphSeconds);
    const auto synthetic = frame_stats_;
    const auto stressed = capture();
    frame_stats_ = kept;
    const fs::path reports = "local/reports";
    write_stats_png(reports / "native-console-stats-1280x720.png", stressed);
    const auto place = check_panel(stressed, "with late frames");
    // The panel and its columns stay where they were, whatever the figures.
    const auto same_box = [](const oa::ui::display_layout::Rect& a,
                             const oa::ui::display_layout::Rect& b) {
        return a.x == b.x && a.y == b.y && a.width == b.width && a.height == b.height;
    };
    if (!same_box(place.panel, first_place.panel) || !same_box(place.graph, first_place.graph) ||
        place.value_right != first_place.value_right || place.row_top != first_place.row_top)
        throw std::runtime_error("console check: +stats moved its panel or its columns");
    const auto& graph = place.graph;
    const int scale = place.scale;
    const int floor_y = graph.y + graph.height;
    const int tick_y = floor_y - panel::line_rise(frame_pacing::kTickBudgetNs) * scale;
    const int dot_y = floor_y - panel::line_rise(allowance) * scale;
    std::size_t under_tick_line = frame_pacing::kFrameGraphColumns;
    for (std::size_t age = 0; age < frame_pacing::kFrameGraphColumns; ++age) {
        const auto column = frame_pacing::frame_history_column(synthetic.history, age);
        const int x = graph.x + graph.width - static_cast<int>(age + 1) * scale;
        const int rise = panel::bar_height(column.frame_ns) * scale;
        const auto color = ui_color_rgb(panel::severity_slot(column.severity, kNoteSlot));
        const bool capped = column.frame_ns >= panel::kGraphTopNs;
        const auto top_color = capped ? ui_color_rgb(static_cast<uint8_t>(kUiColorText)) : color;
        // A bar as high as a line's row covers it.
        const auto covers = [&](int line_y) {
            return line_y < floor_y - rise + (capped ? scale : 0) ||
                   pixel(stressed, x, line_y) == color;
        };
        if (column.severity == TimeSeverity::none || pixel(stressed, x, floor_y - 1) != color ||
            pixel(stressed, x, floor_y - rise) != top_color ||
            (!capped && pixel(stressed, x, floor_y - rise - 1) == color) || !covers(tick_y) ||
            !covers(dot_y))
            throw std::runtime_error(
                "console check: +stats drew the graph's column " + std::to_string(age) +
                " from the right at the wrong height or in the wrong colour"
            );
        if (column.frame_ns < on_time + kNanosecondsPerMillisecond)
            under_tick_line = age;
    }
    if (frame_pacing::frame_history_column(synthetic.history, 0).severity !=
        TimeSeverity::over_tick)
        throw std::runtime_error("console check: +stats did not graph the newest frame last");
    // The lines, behind the bars, over an on-time column: the tick's gray,
    // and at the frame's allowance a dot or a gap in its fainter gray.
    if (under_tick_line == frame_pacing::kFrameGraphColumns)
        throw std::runtime_error("console check: +stats graphed no frame on time");
    const int line_x = graph.x + graph.width - static_cast<int>(under_tick_line + 1) * scale;
    const auto well = [&](int x, int y) {
        return blend_over(
            blend_over(pixel(before, x, y), dark, kPanelOpacity), dark, kGraphOpacity
        );
    };
    const auto line_color = ui_color_rgb(kGraphLineSlot);
    if (pixel(stressed, line_x, tick_y) !=
        blend_over(well(line_x, tick_y), line_color, kTickLineOpacity))
        throw std::runtime_error("console check: +stats drew no line at a tick behind its bars");
    if (allowance < frame_pacing::kTickBudgetNs) {
        const bool dot = (line_x - graph.x) / scale % panel::kDotPitch == 0;
        const auto expected =
            dot ? blend_over(well(line_x, dot_y), line_color, kAllowanceLineOpacity)
                : well(line_x, dot_y);
        if (pixel(stressed, line_x, dot_y) != expected)
            throw std::runtime_error(
                "console check: +stats drew no dotted line at the frame's allowance"
            );
    }
    // Each grade's colour in the table, and the frame row's times
    // right-aligned in their columns, the longest, over a tick, on a red
    // cell.
    oa::ui::display_layout::Rect table_area = place.panel;
    table_area.height = graph.y - place.panel.y;
    const auto counted = [&](const oa::ui::display_layout::Rect& area, uint8_t slot) {
        const auto color = ui_color_rgb(slot);
        std::size_t count = 0;
        for (int y = area.y; y < area.y + area.height; ++y)
            for (int x = area.x; x < area.x + area.width; ++x)
                count += pixel(stressed, x, y) == color ? 1 : 0;
        return count;
    };
    constexpr std::array kGrades{
        TimeSeverity::within_frame, TimeSeverity::within_tick, TimeSeverity::over_tick
    };
    for (const auto grade : kGrades) {
        // An allowance of a tick or more (no limit, or an idle rate) grades
        // no time within a tick.
        if (frame_pacing::time_severity(late, allowance) != TimeSeverity::within_tick &&
            grade == TimeSeverity::within_tick)
            continue;
        const auto slot = panel::severity_slot(grade, kNoteSlot);
        if (counted(graph, slot) == 0 || counted(table_area, slot) == 0)
            throw std::runtime_error(
                "console check: +stats did not show a time of each grade in its colour"
            );
    }
    const auto table = frame_pacing::frame_stats_table(
        synthetic,
        frame_stats_notes(),
        frame_stats_renderer(),
        frame_stats_display(),
        frame_stats_game()
    );
    const auto row_of = [&](FrameStatsRowKind kind, std::string_view label = {}) {
        for (std::size_t index = 0; index < table.row_count; ++index)
            if (table.rows[index].kind == kind &&
                (label.empty() || table.rows[index].label.view() == label))
                return index;
        throw std::runtime_error("console check: +stats showed no row of a kind it always shows");
    };
    // The game mode with the build's version, the renderer and the units in
    // the game.
    const uint32_t revision = enhanced_mode_choice(*this).revision;
    const std::string mode =
        revision == 0 ? std::string("Standard 3.1") : "Enhanced R" + std::to_string(revision);
    const auto& renderer_label = table.rows[row_of(FrameStatsRowKind::renderer)].label.view();
    const auto& units_row = table.rows[row_of(FrameStatsRowKind::count, "units")];
    const auto& mode_row = table.rows[row_of(FrameStatsRowKind::mode)];
    if (mode_row.label.view() != mode ||
        mode_row.values[frame_pacing::kFrameStatsMostColumn].view() !=
            "[" + std::string(engine_version_text()) + "]" ||
        renderer_label.substr(0, frame_stats_renderer_name().size()) !=
            frame_stats_renderer_name() ||
        frame_stats_census_.units == 0 ||
        units_row.values[frame_pacing::kFrameStatsMeanColumn].view() !=
            std::to_string(frame_stats_census_.units))
        throw std::runtime_error(
            "console check: +stats named the mode \"" + std::string(mode_row.label.view()) + " " +
            std::string(mode_row.values[frame_pacing::kFrameStatsMostColumn].view()) +
            "\", the renderer \"" + std::string(renderer_label) + "\" or the units \"" +
            std::string(units_row.values[frame_pacing::kFrameStatsMeanColumn].view()) +
            "\" other than as the game has them"
        );
    // A row names how the screen is shown and the frame the match is drawn
    // at: here a window, or none in a headless run.
    const auto& display_row = table.rows[row_of(FrameStatsRowKind::display)];
    const std::string shown_screen = sdl_.window == nullptr
                                         ? std::string("no window")
                                         : "window " + std::to_string(match_layout_.width) + "x" +
                                               std::to_string(match_layout_.height);
    const bool windowed =
        sdl_.window == nullptr || (SDL_GetWindowFlags(sdl_.window) & SDL_WINDOW_FULLSCREEN) == 0;
    if (windowed && display_row.label.view() != shown_screen)
        throw std::runtime_error(
            "console check: +stats named the screen as \"" + std::string(display_row.label.view()) +
            "\", not \"" + shown_screen + "\""
        );
    const auto frame_row = static_cast<std::size_t>(
        std::find_if(
            table.rows.begin(),
            table.rows.end(),
            [](const auto& row) { return row.kind == FrameStatsRowKind::measure; }
        ) -
        table.rows.begin()
    );
    const int glyph_rows =
        (static_cast<int>(oa::formats::fnt::line_height(*font)) - kLineGapRows) * scale;
    const int row_top = place.row_top[frame_row];
    for (std::size_t column = 0; column < frame_pacing::kFrameStatsValueColumns; ++column) {
        const auto& value = table.rows[frame_row].values[column];
        const int right = place.value_right[column];
        const oa::ui::display_layout::Rect end_of_value{
            right - 2 * scale, row_top, 2 * scale, glyph_rows
        };
        const oa::ui::display_layout::Rect after_value{
            right, row_top, panel::kColumnGap * scale, glyph_rows
        };
        const auto slot = panel::severity_slot(value.severity, kNoteSlot);
        if (value.view().empty() || counted(end_of_value, slot) == 0 ||
            counted(after_value, slot) != 0)
            throw std::runtime_error(
                "console check: +stats did not end the frame row's times at their columns' right "
                "edge"
            );
    }
    const auto& longest = table.rows[frame_row].values[frame_pacing::kFrameStatsMostColumn];
    const int cell_x = place.value_right[frame_pacing::kFrameStatsMostColumn] - 1;
    const int cell_y = row_top + glyph_rows - 1;
    if (longest.severity != TimeSeverity::over_tick ||
        pixel(stressed, cell_x, cell_y) !=
            blend_over(
                blend_over(pixel(before, cell_x, cell_y), dark, kPanelOpacity),
                ui_color_rgb(panel::severity_slot(TimeSeverity::over_tick, kNoteSlot)),
                kOverTickCellOpacity
            ))
        throw std::runtime_error(
            "console check: +stats drew no red cell behind a time over a tick"
        );

    // The same frames over the longest span the player may choose: the
    // panel, its columns and its graph stay where they were, and the
    // timings' heading names the span after its column names in the notes'
    // gray, which the default span leaves out.
    note_seconds(frame_pacing::kMostFrameGraphSeconds);
    const auto spanned = capture();
    frame_stats_ = kept;
    const auto spanned_place = check_panel(spanned, "over a longer span");
    if (!same_box(spanned_place.panel, first_place.panel) ||
        !same_box(spanned_place.graph, first_place.graph) ||
        spanned_place.value_right != first_place.value_right ||
        spanned_place.row_top != first_place.row_top)
        throw std::runtime_error("console check: +stats moved its panel or its columns for a span");
    const auto layout = panel::fit_panel(
                            frame_pacing::frame_stats_widest_table(table.shape),
                            measure,
                            row_height,
                            match_layout_,
                            hud_text_scale()
    )
                            .layout;
    const std::size_t timings = row_of(FrameStatsRowKind::heading, "Timings");
    const int note_x = place.panel.x + layout.note_x[timings] * scale;
    const int note_right =
        place.panel.x + place.panel.width - (panel::kBevel + panel::kPadding) * scale;
    const oa::ui::display_layout::Rect span_note{
        note_x, place.row_top[timings], note_right - note_x, glyph_rows
    };
    const auto note_pixels = [&](const renderer::Surface& shown) {
        const auto color = ui_color_rgb(kNoteSlot);
        std::size_t count = 0;
        for (int y = span_note.y; y < span_note.y + span_note.height; ++y)
            for (int x = span_note.x; x < span_note.x + span_note.width; ++x)
                count += pixel(shown, x, y) == color ? 1 : 0;
        return count;
    };
    if (note_pixels(spanned) == 0 || note_pixels(stressed) != 0)
        throw std::runtime_error(
            "console check: +stats did not name a longer span after the timings' column names, "
            "and only then"
        );

    // At 640x480 the panel leaves its graph out, and the detail after it
    // until it fits, at scale 1, at its inset in the bottom right quarter,
    // changing nothing outside it.
    match_layout_ = lay_out_match(kCanvasWidth, kCanvasHeight);
    show_frame_stats(false);
    before = capture();
    show_frame_stats(true);
    // Over the two seconds of frames, so that its picture shows times.
    frame_stats_ = synthetic;
    const auto small = capture();
    frame_stats_ = kept;
    const auto small_place = check_panel(small, "fitted");
    write_stats_png(reports / "native-console-stats-640x480.png", small);
    if (small_place.scale != 1 || small_place.left_out == 0 || small_place.graph.width != 0)
        throw std::runtime_error(
            "console check: +stats at 640x480 kept its graph or drew at scale " +
            std::to_string(small_place.scale)
        );

    enter_line("+stats 0");
    if (frame_stats_shown_ || changed(before, capture()) != 0 || frame_stats_place_)
        throw std::runtime_error("console check: +stats 0 left the frame statistics drawn");
    enter_line("+stats");
    if (!frame_stats_shown_)
        throw std::runtime_error("console check: +stats did not show the statistics again");
    enter_line("+stats");
    if (frame_stats_shown_ || changed(before, capture()) != 0)
        throw std::runtime_error("console check: +stats typed again left the statistics drawn");
    match_layout_ = saved_layout;
    render_match_surface();
}

} // namespace oa::app
