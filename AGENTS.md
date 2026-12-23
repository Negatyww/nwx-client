# NWX Client — instrukcje projektu

> Ten plik jest ładowany automatycznie przez OpenCode. Trzymaj go aktualnym — to jedyne miejsce, gdzie zapisujemy kontekst projektu i twarde reguły.

## 1. Co to jest

**NWX Client** — klient do Minecrafta Java Edition (Fabric) na wersję **1.21**.
Klient typu PvP (styl RWD Client / Grim Client), ale z naciskiem na **self-destruct**: po wyłączeniu nie zostają widoczne ślady w grze, w logach ani w systemie.

W tej społeczności „ghost client" **nie** znaczy „tylko legit moduły". Znaczy: pełny zestaw cheatów PvP + maksymalne zacieranie dowodów.

## 2. Stan projektu

- Baza: oficjalny **ThunderHack-Recode** (`https://github.com/Pan4ur/ThunderHack-Recode`, commit `49c76bc`, MC 1.21), mechanicznie przemianowany na `dev.nwx` / `nwx`. Wcześniejszy własny port na 1.21.11 jest odrzucony (backup w `%TEMP%\opencode\nwx-1.21.11-backup`).
- Stan: 565 plików Java (~50,8k linii), ~228 modułów, 55 mixinów klienckich, ClickGUI (`P`), HUD, configi, komendy (`@help`). `gradlew build` przechodzi, `gradlew runClient` startuje bez błędów mixinów.
- Pakiety i zasoby przemianowane: `thunder.hack` → `dev.nwx`, `assets/thunderhack` → `assets/nwx`, entrypoint `dev.nwx.NWX`, mod id `nwx`, wersja `1.0.0`.
- Build: Gradle wrapper 8.8 + Fabric Loom `1.7-SNAPSHOT` (realnie 1.7.4), Orbit `0.2.3` wliczony w jar, Baritone (compileOnly), Netty proxy wliczone w jar.
- Configi: `run/config/nwx` (`ConfigManager.MAIN_FOLDER`) — **memory-only**: przy starcie/zamknięciu i auto-save nic nie jest zapisywane. Katalogi powstają dopiero przy jawnym zapisie (np. `@cfg save`, zapis z GUI). Odczyt istniejących configów działa.
- Wyłączone przy imporcie (ślad/telemetria): `syncVersion`, pobieranie contributorów/stargazerów/commitów z GitHuba, `TelemetryManager`, `RPC`, `UnHook`, `ModuleShutdownHook`, natywny katalog Discord, TrayIcon/notyfikacje systemowe, auto update-check.
- **Self-destruct działa**: `dev.nwx.selfdestruct` (`DestructController`, `TargetRegistry`, `JarLockRelease`, `Cleaner`, `Verifier`) + moduł `SelfDestruct` (`Mode`: `DryRun` domyślnie / `PanicOnly` / `Execute`). `JarLockRelease` zamyka zipfs i podmienia/zamyka `KnotClassLoader` URLClassLoader, więc `mods/nwx-1.0.0.jar` znika od razu, mimo że Fabric trzyma go otwarty.
- Repozytorium: `https://github.com/Negatyww/nwx-client`. Licencja: **GPL-3.0** (zachowany `LICENSE` i atrybucja w `fabric.mod.json`).

## 3. Stack

| Element | Wybór |
|:--|:--|
| Minecraft | 1.21 |
| Loader | Fabric `0.15.11` |
| Build | Gradle wrapper `8.8` + Fabric Loom `1.7-SNAPSHOT` |
| Mappings | Yarn `1.21+build.2` |
| Fabric API | `0.100.3+1.21` |
| Język | Java 21 (`C:\Users\PC\.jdks\jdk-21.0.13.1+2`) |
| Event bus | Orbit `0.2.3` (`NWX.EVENT_BUS`, wbudowany w jar) |
| UI | ClickGUI / ThunderGui / HUD z ThunderHack-Recode (`P`, komendy `@`) |
| Licencja | GPL-3.0 |

## 4. Architektura

```text
dev.nwx
├── NWX                  — entrypoint (ModInitializer, MOD_ID = "nwx")
├── core                 — Core, Managers, manager/{client,player,world}, hooks
├── events / injection   — eventy Orbit + 55 mixinów (nwx.mixins.json)
├── features/modules     — ~228 modułów: combat, movement, render, player, misc, client
├── features/cmd         — komendy (`@help`, `@cfg`, `@bind`, ...)
├── features/hud         — elementy HUD (WaterMark, KeyBinds, ...)
├── gui                  — ClickGUI, ThunderGui, fonty, main menu
├── setting              — Bool/Num/Enum/Color/Key/Bind
├── utility              — render 2D/3D, math, player, world
└── selfdestruct         — DestructController, TargetRegistry, Cleaner, Verifier, DestructStep
```

Zasady:
- Moduły dziedziczą po `dev.nwx.features.modules.Module`, mają `Category`, bindy i `Setting`i; hooki przez `@EventHandler` Orbit.
- Event bus: Orbit (`NWX.EVENT_BUS`), nowe zdarzenia dziedziczą po `Event`.
- UI i render: z ThunderHack-Recode (własne shadery/fonty w `assets/nwx`).

## 5. Jak to działa (przepływ)

1. **Start** — Fabric entrypoint `dev.nwx.NWX` → Orbit `EVENT_BUS`, `Managers.init()` (configi, moduły, przyjaciele, makra, waypointy, proxy, dźwięki), `Managers.subscribe()`, `Render2DEngine.initShaders()`, rejestracja `ManagerShutdownHook`.
2. **Tick** — eventy Orbit z mixinów → moduły i managery.
3. **Render 3D** — mixiny `GameRenderer`/`WorldRenderer` → ESP, tracers, nametags, chams.
4. **Render 2D** — `DrawContext`/`InGameHud` → HUD, notyfikacje, ClickGUI.
5. **Input** — mixiny `Keyboard`/`Mouse` → bindy, ClickGUI, rotation manager; po panicu wejście jest odcięte.
6. **Config** — `ConfigManager` czyta z `run/config/nwx`, zapisuje wyłącznie na jawne polecenie użytkownika; brak auto-save i zapisu przy wyjściu.
7. **Self-destruct — DryRun** — moduł tylko raportuje plan na czacie, zero zmian na dysku.
8. **Self-destruct — PanicOnly** — natychmiastowy panic: odpięcie modułów i managerów, zamknięcie ekranu, wyczyszczenie czatu/notyfikacji, zatrzymanie `AsyncManager`, przywrócenie ikony okna; zero I/O.
9. **Self-destruct - Execute** - panic, losowy kod 4-cyfrowy w czacie, wpisanie `<kod>` (przechwycone w `MixinClientPlayNetworkHandler`, nie leci na serwer) uruchamia po `Delay` s czyszczenie z allowlisty; `<kod> cancel` przerywa. `Cleaner` przerywa przy pierwszym błędzie, `JarLockRelease` zwalnia uchwyty Fabric na własnym jarze (usunięcie działa w trakcie gry; fallback: deferred do wyjścia JVM), a `Verifier` sprawdza pozostałości.

## 6. Self-destruct — zasady nienegocjowalne

1. **Nie pisać > usuwać.** Każdy plik zostawia wpis w USN Journal. Lepiej nie tworzyć niż czyścić.
2. **Kasowanie jest dowodem.** Usunięcie pliku dodaje wpis; wyczyszczenie event logów to event 1102.
3. **Destruct etapowy:** (a) natychmiastowe zabicie UI/modułów w RAM, (b) odroczone czyszczenie własnych plików, (c) opcjonalne — nigdy OS.
4. **Nigdy nie kasuj plików podczas trwającego screenshare.**
5. **Allowlista ścieżek** — cleaner może dotknąć wyłącznie:
   - `mods/nwx*.jar`
   - `config/nwx/**`
   - własnych linii w `logs/latest.log`
6. **Domyślnie dry-run.** Usuwanie dopiero po potwierdzeniu; abort przy pierwszym błędzie.
7. **Configi memory-only** — domyślnie nic nie ląduje na dysku.

## 7. Czego NIE robimy (twarde granice)

- Zero operacji na rejestrze Windows.
- Zero dotykania `C:\Windows\Prefetch`, USN Journal, event logów.
- Zero dotykania `%TEMP%`, `%APPDATA%`, `Recent`, dokumentów użytkownika.
- Zero podnoszenia uprawnień, UAC, sterowników, DLL na dysku, child-processów.
- Zero „poprawiania" powyższych zasad bez wyraźnej zgody użytkownika.

Powód: to wszystko zostawia więcej śladów, niż usuwa, i realnie może zepsuć system.

## 8. Konwencje kodu

- Pakiety: `dev.nwx.*`, klasy PascalCase, moduły bez sufiksu `Module`.
- Nowy kod trzyma styl otoczenia; brak `System.out` — tylko logger klienta.
- Zero logów zawierających nazwę klienta w normalnej pracy.
- Nazwy modułów i ustawień po angielsku; komentarze i dokumentacja po polsku.
- Jeden plik = jedna klasa publiczna (zostawione wyjątki z upstreamu dozwolone).

## 9. Weryfikacja przed commitem

```bash
./gradlew build
```

- Build musi przechodzić bez błędów.
- Brak nowych plików poza `src/`, `gradle/`, root configami.
- Self-destruct testowany wyłącznie na osobnym profilu/instancji MC; logikę `TargetRegistry`/`JarLockRelease`/`Cleaner`/`Verifier` można testować poza grą (test standalone, obecnie `ALL PASS`). `JarLockRelease` zweryfikowany na izolowanej instancji Fabric 0.20.1: jar usuwa się w trakcie działania gry, gra kończy się bez crash-reportu.
- Testy na osobnym profilu/instancji MC, nigdy na głównej instalacji.
- Po teście `runClient` usuwać katalog `run/` (artefakt testowy).

## 10. Log decyzji

| Data | Decyzja |
|:--|:--|
| 2026-12-21 | Configi: memory-only |
| 2026-12-21 | Zakres self-destructu: pamięć + własne pliki. Bez OS. |
| 2026-12-21 | `OPENCODE.md` usunięty — jedynym plikiem instrukcji jest `AGENTS.md` |
| 2026-12-21 | Toolchain: Temurin JDK 21 w `~/.jdks` |
| 2026-12-21 | Zwrot: własny port 1.21.11 odrzucony; baza = oficjalny ThunderHack-Recode na 1.21, pakiety/zasoby przemianowane na `dev.nwx` / `nwx`, GPL-3.0 zachowane |
| 2026-12-21 | Usunięte: RPC, UnHook, natywny Discord, telemetria, GitHub sync, TrayIcon; configi w `config/nwx` |
| 2026-12-22 | Configi memory-only: brak tworzenia katalogów przy starcie, brak auto-save (Core), brak zapisu w shutdown hooku; zapis tylko na jawne polecenie |
| 2026-12-22 | Self-destruct wpięty w bazę: DryRun/PanicOnly/Execute, kod potwierdzający na czacie, allowlista + deferred dla zablokowanego jara/logu, verifier |
| 2026-12-22 | Weryfikacja: `gradlew build` OK, `runClient` startuje bez błędów mixinów, `run/config/nwx` nie powstaje, test logiki self-destructu `ALL PASS` |
| 2026-12-22 | Naprawa wymuszonego usuwania jara: `Files.delete` na zablokowanym pliku rzucał `FileSystemException` (nie `AccessDeniedException`); dodano `JarLockRelease` (zamknięcie zipfs + podmiana/close `urlLoader` Fabric), catch `FileSystemException`, pre-load klas po usunięciu jara i fallback deferred w shutdown hooku. Test na izolowanej instancji: jar usunięty w trakcie gry, brak crash-reportu |
| 2026-12-23 | Audyt po-panicowy: guardy `DestructController.isDestructed()` w hookach mixinów (m.in. `MixinInGameHud` — `WindowsScreen`, `MixinWorldRenderer.replaceShaderHook`), `Verifier` bez enum-switch (brak syntetycznej klasy `$1` po usunięciu jara), `Cleaner.preloadAfterDelete()` ładuje potrzebne klasy przed usunięciem jara, `Module.fullNullCheck()` zwraca true po destruct, panic resetuje stan gry/inputu i odpina managery, brak komunikatu sukcesu (czat jest czyszczony), markery logów obejmują komunikaty self-destruct |
| 2026-12-23 | Weryfikacja na izolowanej instancji Fabric 0.20.1 (tymczasowy harness usunięty przed finalnym buildem): Execute po potwierdzeniu kodem → `CLEANED`, `mods/nwx-1.0.0.jar` usunięty w trakcie gry, `config/nwx` nie istnieje, własne linie z `logs/latest.log` usunięte (0 markerów klienta), przejście na `TitleScreen`/`GameMenuScreen` i dalsze ticki bez `NoClassDefFoundError`, brak crash-reportów; finalny build bez śladów selftest |

## 11. Git Commit Guidelines

Przy każdym tworzeniu commita (niezależnie od tego, czy commitujesz bezpośrednio, czy proponujesz wiadomość commita) **zawsze** dodawaj na samym końcu wiadomości — po jednej pustej linii — poniższą stopkę `Co-Authored-By`:

```text
Co-Authored-By: opencode-agent[bot] <opencode-agent[bot]@users.noreply.github.com>
```
