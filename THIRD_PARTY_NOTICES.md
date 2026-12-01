# Third-party notices

## LuaJ 3.0.1

The parser and supporting types are distributed in `lib/luaj-jse-3.0.1.jar` and included in the compiled mod JAR.

- Project: https://github.com/luaj/luaj
- Artifact: https://repo.maven.apache.org/maven2/org/luaj/luaj-jse/3.0.1/
- License: MIT; see `lib/LUAJ-LICENSE.txt`.
- SHA-256: `9b1f0a3e8f68427c6d74c2bf00ae0e6dbfce35994d3001fed4cef6ecda50be55`.

## ZombieBuddy and Project Zomboid

ZombieBuddy is a runtime requirement and a compile-only dependency. Obtain it separately from its author: https://github.com/zed-0xff/ZombieBuddy.

This repository does not include the ZombieBuddy JAR or Project Zomboid game files. Classes under `tests/runtime/zombie` are minimal test doubles written for this project's simulated-runtime tests; they are not game implementations and are not included in the distributed mod JAR.

The script hashes under `resources/reviewed-shared.properties` identify reviewed versions of third-party scripts. They do not include or redistribute those scripts. Real-mod integration tests read separately installed Workshop files.
