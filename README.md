# Yesterday's Noise

At night, you hear the sounds you made yesterday, from the exact spot where you made them.

By day the mod remembers short runs of what players do: steps, doors, chests, digging, building, eating.
The next night it plays one back somewhere near you, with the real gaps between the sounds. Chest lids lift
and doors swing as they did when you used them. Turn around and you may catch a glimpse before it stops.
Very rarely, it plays something from weeks ago.

- Harmless. The moving doors and lids are only shown on players' screens. The real blocks never change, so
  nothing gets in and nothing is lost.
- Install it on the server, or in your own game for single player. Players joining a server do not need it.
- Settings: `config/yesterdays_noise.properties`.
- For operators: `/yesterday replay` plays the newest remembered run near you now, `/yesterday status` counts what is
  remembered, `/yesterday clear` forgets everything.
- Works in worlds and dimensions with a normal day and night, so not in the Nether or the End.
- Safe to remove. Its memory is one file, `data/yesterdays_noise.bin`, in the world folder.

## Building

Needs Java 21; Java 17 is downloaded automatically for Forge.

- Everything: `./gradlew build` (on Windows: `gradlew.bat build`)
- One version: `./gradlew :fabric-1.20.1:build`
- Finished files: `<version>/build/libs/`
