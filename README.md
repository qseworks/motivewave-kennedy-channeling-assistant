# Kennedy Channeling Assistant

Mark the wave pivots on your MotiveWave chart. The study draws the **base**, **acceleration** and **deceleration** channels as soon as you supply each set of anchors. It supports rising and falling counts. You choose the wave labels. The study places no orders and sends no alerts.

**[Download the v1.0.0 JAR](https://github.com/qseworks/motivewave-kennedy-channeling-assistant/releases/download/v1.0.0/KennedyChannelingAssistant.jar)** · [Release notes](https://github.com/qseworks/motivewave-kennedy-channeling-assistant/releases/tag/v1.0.0) · [Installation](#add-the-study)

> The packaged study passed 1,619 headless checks. Desktop import, native mouse handling and restoring pivots after reopening a workspace remain unverified in MotiveWave.

![Rising example with a blue base, orange acceleration and violet deceleration channel](docs/bullish.png)

*The images here use the packaged study's drawing code over fictional candles. They are headless previews.*

## Add the study

1. Use a MotiveWave installation that supports Java 25 studies. Download `KennedyChannelingAssistant.jar` from the [v1.0.0 release](https://github.com/qseworks/motivewave-kennedy-channeling-assistant/releases/tag/v1.0.0) or [build it from source](#build-and-test). The source archives are for developers.
2. On a temporary chart, choose **Study → All Studies → Import** and select the JAR. See [MotiveWave's import guide](https://docs.motivewave.com/knowledge-base/study/add-a-custom-study).
3. For the current source build, choose **Study → qseworks → Kennedy Channeling Assistant**. The published v1.0.0 JAR uses **Study → QSE Works**. Both versions also appear in **All Studies**. Start on a linear price chart with standard time bars and enough history to cover the whole count.

| JAR | SHA-256 |
|---|---|
| Published v1.0.0 | `88d153f8e4b588edfe59a7aff922caa2458185eade0de10bfc6b989ad9ac1369` |
| Current `qseworks` build | `fb27e67f9092405af4649e7391ac8b531ce4062ee96f2342b22efed63a773265` |

## Mark a count

Select **Mark P0** at the lower left. Click near the desired high or low of each successive bar. The study saves the closer extreme at the instrument's tick precision. While marking, right-click a bar to choose its high or low explicitly.

| Mark | Select | New channel | Direct line | Parallel through |
| --- | --- | --- | --- | --- |
| P0 | Start of wave 1 | | | |
| P1 | End of wave 1 | | | |
| P2 | End of wave 2 | Base | P0 → P2 | P1 |
| P3 | End of wave 3 | Acceleration | P1 → P3 | P2 |
| A | End of internal A in wave 4 | | | |
| B | End of internal B in wave 4 | Deceleration | P3 → B | A |

**B completes the corrective channel.** There is no need to mark C or the end of wave 4. If A starts later than P3, right-click a study line or control, choose **Move pivot → A0**, and mark a bar strictly between P3 and A. **Use P3 as A origin** removes this override. The separate traditional terminating channel is outside this study.

- **Stop** pauses marking and gives the plot back to the chart. Select **Mark** to continue. Marking also stops after B.
- **Move** a pivot by clicking its dot or label while paused, then clicking the replacement bar. Use the context menu for crowded labels.
- **Back** removes the last pivot in the sequence. **Reset → Clear?** clears this count. Click elsewhere to cancel confirmation.
- **Display** controls colors, visibility, line width, dashed midlines, projection and labels. Move controls to the upper left if they cover a bar.
- **Pivots** lets you type an exact bar start and price, for example `2026-01-05T14:30:00Z 102.50`. UTC timestamps or epoch milliseconds work. Separate the fields with a space. Use a decimal point. Leave A0 blank for the usual P3 origin.

## Read the legend

The first move from P0 to P1 sets the direction. Each arrow names the boundary whose penetration would be consistent with a possible next stage. A question mark keeps that interpretation provisional. These are static reminders. The study never checks a close, records a crossing or labels earlier bars as signals.

| Boundary to watch | Rising count | Falling count | Possible interpretation |
| --- | --- | --- | --- |
| Base | Above upper | Below lower | Wave 3 developing |
| Acceleration | Below lower | Above upper | Wave 4 underway |
| Deceleration | Above upper | Below lower | Wave 5 developing |

![Falling example with reversed boundary directions and the same pivot order](docs/bearish.png)

### How projection and saving work

Both boundaries begin at the first direct-line anchor and project to the plot's right edge. Turn projection off to end both at the second direct-line anchor. Each layout uses MotiveWave's double-precision time and price translations for the actual bar starts. On equal-width time bars, a weekend gap consumes only the space the chart displays. The parallel uses the same slope through its own pivot. The dashed midline bisects their vertical separation.

Use **linear prices**. On transformed scales the drawing follows displayed coordinates, so a midpoint can differ from the arithmetic price midpoint. Use standard time bars with unique start times. Log charts and variable-width bars are outside the supported scope.

Pivots are snapshots stored in study settings. Save the chart normally. A developing candle's later high or low will not move a mark automatically. Each chart pick binds the count to the symbol, bar size and regular-hours flag. If these change, return to the original chart or reset. A count entered entirely by hand has no symbol binding until the first chart pick.

Use separate, strictly increasing bar times. If a bar is unavailable, load more history or correct its timestamp. Missing, out-of-order, duplicate or zero-width inputs suppress the affected stage and later stages, leaving valid earlier channels visible. A rejected chart edit keeps the saved pivots intact.

## Build and test

Use Bash and JDK 25 or newer. The build targets Java 25 and reads the installed SDK. On macOS the default application path is `/Applications/MotiveWave.app/Contents`.

```sh
./build.sh
```

Set `JAVA_HOME` to choose a JDK. For another installation, set `MOTIVEWAVE_HOME` to the directory containing `Java` and `javafx`, or provide `MW_SDK` (SDK JAR) and `MW_RUNTIME` (application and JavaFX classpath). With only the SDK, `./build.sh --jar-only` skips the runtime tests. The build writes to `build/` and `dist/` and never installs an extension.

The default test run loads the packaged class, checks the study header and bytecode, and exercises SDK lifecycle, click and menu callbacks. It uses synthetic chart services, the SDK's `SettingsBase` serialization and a replacement redraw callback. It checks incidence, parallelism, mirrored hypotheses, edits, history shifts, invalid settings, clipping, zoom, saved settings and figure replacement. It renders both example images into `build/`.

**Desktop verification still needed.** On a disposable chart, import the JAR, mark six pivots, edit one, zoom and pan, then save and reopen the chart. Check that the same bars and prices return. Check **Back** removes the corrective channel and **Reset** clears the drawing. Headless tests cannot confirm the platform's import dialog, mouse routing or workspace persistence.

## References

The geometry follows Jeffrey Kennedy's *Trading the Line* (2009), chapter 5, especially figures 5-2 through 5-5, 5-11, 5-14 and 5-19, and the *Kennedy Channeling Technique* lessons. The implementation uses the [MotiveWave SDK programming guide](https://www.motivewave.com/sdk/MotiveWave_SDK_Programming_Guide.md), [Study callbacks](https://www.motivewave.com/sdk/javadoc/com/motivewave/platform/sdk/study/Study.html) and [custom figures](https://www.motivewave.com/sdk/javadoc/com/motivewave/platform/sdk/draw/Figure.html). No course material or vendor libraries are bundled.
