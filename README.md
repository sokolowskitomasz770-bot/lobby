# NEMO HUB - fioletowe lobby (Paper 1.21.11, Java 21)

## Jak zdobyć plik .jar
A) Masz Mavena i JDK 21:  `mvn clean package`  ->  `target/NemoHubLobby.jar`
B) Bez instalowania: wrzuć ten folder na GitHub (nowe repo), wejdź w zakładkę Actions -> "Build" -> pobierz artefakt NemoHubLobby.

## Instalacja
1. NemoHubLobby.jar do `plugins/` serwera lobby (Paper 1.21.11, Java 21).
2. Start serwera: plugin sam tworzy pusty świat `nemohub_lobby` i buduje fioletową mapę (wyspa, mur, iglica, platforma trybu).
3. Otwórz `plugins/NemoHubLobby/config.yml` i ustaw `server.ip` na prawdziwe IP.

## Tryby (gdzie teleportuje)
Platforma i kompas prowadzą do trybu. Ustawiasz to komendami (wymaga `nemohub.admin` / OP):
- `/lobby mode set anarchiaffa bungee anarchiaffa`  - przenosi na serwer o tej nazwie w BungeeCord/Velocity
- `/lobby mode set anarchiaffa location`            - teleport na ten sam serwer w miejsce, gdzie stoisz
- `/lobby mode set anarchiaffa command warp ffa`    - gracz wykonuje komendę
Nowy tryb: `/lobby mode add <id> <nazwa>` + `/lobby build` (dodaje nową platformę).
Odbudowa mapy: `/lobby build`.
