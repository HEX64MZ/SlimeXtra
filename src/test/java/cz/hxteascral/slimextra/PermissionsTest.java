package cz.hxteascral.slimextra;

import cz.hxteascral.slimextra.core.Permissions;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.permissions.*;
import org.bukkit.plugin.*;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.io.*;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicReference;
import java.util.*;
import java.util.logging.Logger;
import static org.junit.jupiter.api.Assertions.*;

class PermissionsTest {
    private static Plugin plugin;

    @BeforeAll static void registerRealBukkitPermissions() throws Exception {
        AtomicReference<PluginManager> manager = new AtomicReference<>();
        Server server = (Server) Proxy.newProxyInstance(Server.class.getClassLoader(), new Class<?>[]{Server.class}, (p,m,a) -> switch(m.getName()) {
            case "getPluginManager" -> manager.get();
            case "getLogger" -> Logger.getLogger("permission-test");
            case "getName", "getVersion", "getBukkitVersion" -> "test";
            case "toString" -> "test-server";
            default -> throw new UnsupportedOperationException(m.getName());
        });
        Map<String, Permission> definitions = new HashMap<>();
        manager.set((PluginManager) Proxy.newProxyInstance(PluginManager.class.getClassLoader(), new Class<?>[]{PluginManager.class}, (p,m,a) -> switch(m.getName()) {
            case "getPermission" -> definitions.get(a[0]);
            case "getDefaultPermissions" -> definitions.values().stream().filter(permission -> permission.getDefault().getValue((boolean) a[0])).collect(java.util.stream.Collectors.toSet());
            case "getPermissionSubscriptions", "getDefaultPermSubscriptions" -> Set.of();
            case "subscribeToPermission", "unsubscribeFromPermission", "subscribeToDefaultPerms", "unsubscribeFromDefaultPerms" -> null;
            default -> throw new UnsupportedOperationException(m.getName());
        }));
        var field = Bukkit.class.getDeclaredField("server");
        field.setAccessible(true);
        field.set(null, server);
        PluginDescriptionFile description;
        try (Reader reader = new InputStreamReader(PermissionsTest.class.getResourceAsStream("/plugin.yml"))) {
            description = new PluginDescriptionFile(reader);
        }
        for (Permission permission : description.getPermissions()) definitions.put(permission.getName(), permission);
        assertEquals(17, description.getPermissions().size());
        plugin = (Plugin) Proxy.newProxyInstance(Plugin.class.getClassLoader(), new Class<?>[]{Plugin.class}, (p,m,a) -> switch(m.getName()) {
            case "isEnabled" -> true;
            case "getName" -> "SlimeXtra";
            case "getDescription" -> description;
            case "getLogger" -> Logger.getLogger("permission-test");
            case "hashCode" -> System.identityHashCode(p);
            case "equals" -> p == a[0];
            default -> throw new UnsupportedOperationException(m.getName());
        });
    }

    private PermissibleBase user(boolean op) {
        return new PermissibleBase(new ServerOperator() {
            public boolean isOp() { return op; }
            public void setOp(boolean value) { throw new UnsupportedOperationException(); }
        });
    }

    @Test void ordinaryAndOpPlayersHaveGameplayButNotAdministration() {
        for (boolean op : new boolean[]{false,true}) {
            var user = user(op);
            for (String addon : new String[]{"holograms","headlimiter","storage","tinkertools"}) {
                assertTrue(user.hasPermission("slimextra."+addon+".use"), addon);
                assertFalse(user.hasPermission("slimextra."+addon+".admin"), addon);
            }
            assertFalse(user.hasPermission("slimextra.admin"));
            assertFalse(user.hasPermission("slimextra.utools.admin"));
            assertFalse(user.hasPermission("slimextra.audit.lookup"));
            assertFalse(user.hasPermission("slimextra.audit.rollback"));
            assertFalse(user.hasPermission("slimextra.admin-tools.use"));
            assertFalse(user.hasPermission("slimextra.headlimiter.bypass"));
            assertFalse(user.hasPermission("slimextra.headlimiter.wilderness.bypass"));
            assertFalse(user.hasPermission("slimextra.tinkertools.prevent-ender-teleport"));
        }
    }

    @Test void addonAdminDoesNotGrantUnrelatedAdministrationOrLimitBypasses() {
        var user = user(false);
        user.addAttachment(plugin, "slimextra.tinkertools.admin", true);
        assertTrue(user.hasPermission("slimextra.tinkertools.admin"));
        assertTrue(user.hasPermission("slimextra.tinkertools.use"));
        assertFalse(user.hasPermission("slimextra.admin-tools.admin"));
        assertFalse(user.hasPermission("slimextra.headlimiter.bypass"));
        assertFalse(user.hasPermission("slimextra.admin"));
    }

    @Test void fullAdminIncludesNativeGatesButNotOptionalEnderProtection() {
        var user = user(false);
        user.addAttachment(plugin, "slimextra.admin", true);
        for (String node : new String[]{"slimextra.admin-tools.use","slimextra.admin-tools.admin","slimextra.tinkertools.admin","slimextra.holograms.admin","slimextra.headlimiter.admin","slimextra.storage.admin","slimextra.utools.admin","slimextra.audit.lookup","slimextra.audit.rollback","slimefun.cheat.items","slimefun.command.timings"})
            assertTrue(user.hasPermission(node), node);
        assertFalse(user.hasPermission("slimextra.tinkertools.prevent-ender-teleport"));
    }

    @Test void auditLookupAndRecoveryAreSeparateGrants() {
        var reader = user(false);
        reader.addAttachment(plugin, "slimextra.audit.lookup", true);
        assertTrue(reader.hasPermission("slimextra.audit.lookup"));
        assertFalse(reader.hasPermission("slimextra.audit.rollback"));
        var restorer = user(false);
        restorer.addAttachment(plugin, "slimextra.audit.rollback", true);
        assertTrue(restorer.hasPermission("slimextra.audit.lookup"));
        assertFalse(restorer.hasPermission("slimextra.admin"));
    }

    @Test void legacyMenuActionsStillRequireAdministration() {
        assertEquals("slimextra.admin-tools.admin", Permissions.canonical("slimextra.admin-tools.console"));
        assertEquals("slimextra.tinkertools.admin", Permissions.canonical("slimextra.tinkertools.commands.give"));
        assertEquals("slimextra.tinkertools.use", Permissions.canonical("slimextra.tinkertools.commands.guide"));
        assertEquals("slimextra.tinkertools.prevent-ender-teleport", Permissions.canonical("slimextra.tinkertools.modifiers.ender.prohibittp"));
        assertEquals("custom.my-panel", Permissions.canonical("custom.my-panel"));
        assertEquals("slimefun.cheat.items", Permissions.canonical("slimefun.cheat.items"));
        assertEquals("slimextra.admin-tools.custom-restriction", Permissions.canonical("slimextra.admin-tools.custom-restriction"));
    }

    @Test void oldGranularGrantsDoNotSilentlyEscalateIntoFullAdministration() {
        var user = user(false);
        user.addAttachment(plugin, "slimextra.tinkertools.commands.give", true);
        assertFalse(user.hasPermission("slimextra.tinkertools.admin"));
        assertFalse(user.hasPermission("slimextra.admin"));
    }

    @Test void headLimiterReloadAndTheTwoBypassesAreIndependent() {
        var user = user(false);
        user.addAttachment(plugin, "slimextra.headlimiter.admin", true);
        assertFalse(user.hasPermission("slimextra.headlimiter.bypass"));
        assertFalse(user.hasPermission("slimextra.headlimiter.wilderness.bypass"));
        user.addAttachment(plugin, "slimextra.headlimiter.bypass", true);
        assertTrue(user.hasPermission("slimextra.headlimiter.bypass"));
        assertFalse(user.hasPermission("slimextra.headlimiter.wilderness.bypass"));
    }
}
