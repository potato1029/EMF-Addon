# EMF Addon

Standalone Paper plugin for **Paper 1.21.11** and **EvenMoreFish 2.6.0**.

## Features
- `/fish sell` dispatches the original `/emf shop` command.
- `/fish journal` dispatches the original `/emf journal` command.
- `/fishingadmin` opens a GUI to add the item in your main hand, edit its relative weight, enable/disable it, and remove it.
- The item is cloned and serialized through EvenMoreFish's own version provider using its raw-NBT item support.

## Build
Requires JDK 21.

```bash
./gradlew build
```

The jar is produced in `build/libs/`.

## Install
1. Keep EvenMoreFish 2.6.0 installed.
2. Put `EMFAddon-1.0.0.jar` in `plugins/`.
3. Restart the server.
4. Grant `emfaddon.admin` to trusted administrators.

Custom catches are saved in this plugin's config and generated EMF rarity files are written as `plugins/EvenMoreFish/rarities/emfaddon_*.yml`.

## Important probability note
EMF uses relative weights. A configured weight is not a guaranteed absolute percentage because the final selection also depends on the active rarity pool, requirements, modifiers, rods, and fishing context.

## Compatibility
This initial release targets Paper 1.21.11 + EvenMoreFish 2.6.0. Test on a staging server before production. Existing EMF shop, journal, competitions, and fishing systems remain owned by EvenMoreFish.
