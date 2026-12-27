# Included components

Cargo Cloner adapts the Cargo Configurator workflow from the supplied LiteXpansion source (GPL-3.0). SlimeXtra uses the same license.

Gameplay source was imported from SFAdmin, SFHolo, TinkerTools v1, HeadLimiter, and Barrels. Original attribution headers and available licenses are retained in src/ and licenses/. TinkerTools v1 and Barrels source is distributed with the corresponding license texts. No SlotMachine or TinkerToolsV2 source is included.

The production JAR bundles InfinityLib recovered from the supplied addon dependency. Its existing binary and the supplied SlimefunUnited compile dependency are retained under build-deps/repository using project-local Maven coordinates; neither is claimed to be a published upstream release. Keep this directory with the source. Other compile dependencies are resolved by Maven from Central and Paper's repository. Paper downloads and caches the declared database libraries separately: H2 2.4.240 (MPL 2.0 / EPL 1.0), MySQL Connector/J 9.6.0 (GPLv2 with Universal FOSS Exception), and MariaDB Connector/J 3.5.6 (LGPL 2.1 or later). Database driver archives retain their own third-party notices in Paper's library cache.

Paper, SlimefunUnited, ProtocolLib, Adventure, Gson, Guava, JOML and annotations are compile/runtime-provided dependencies and are not repackaged, except for the explicitly listed bundled components. Optional Nexo, Towny, ProtocolLib and PlaceholderAPI plugins must be installed separately when their features are used.

## utools

Tool implementations are bundled from the supplied SlimefunTools-1.0.0(6).jar (SHA-256 db1adcf386ceb4e388db74fdbda838e4368f5f73fbc7451ca04fcb23224599f7). SlimeXtra supplies the module entry point, shared tool base and reload command, and retains the original SlimefunTools item-data namespace.
