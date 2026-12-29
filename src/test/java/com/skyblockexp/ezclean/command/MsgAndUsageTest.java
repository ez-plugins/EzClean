package com.skyblockexp.ezclean.command;

import java.lang.classfile.ClassFile;
import java.lang.constant.ClassDesc;
import java.lang.constant.ConstantDescs;
import java.lang.constant.MethodTypeDesc;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;

import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

class MsgAndUsageTest {

    @Test
    void prefixReadsAsBrandedText() {
        String legacy = LegacyComponentSerializer.legacySection().serialize(Msg.PREFIX);
        assertEquals("[EzClean] ", legacy.replaceAll("\u00a7.", ""));
    }

    /**
     * A plugin class whose public signature refers to an absent optional dependency (as
     * EzCleanPlugin refers to Vault) makes method lookup fail with a LinkageError.
     */
    @Test
    void jarLookupSurvivesMissingOptionalDependency() throws Exception {
        Plugin plugin = pluginReferringToMissingType();
        assertThrows(LinkageError.class, () -> plugin.getClass().getMethod("getFile"));

        Method method = UsageSubcommand.class.getDeclaredMethod("getPluginJarFile", Plugin.class);
        method.setAccessible(true);

        assertNull(method.invoke(mock(UsageSubcommand.class), plugin));
    }

    /** Generates a plugin with a {@code getName()} and a method returning a type that does not exist. */
    private static Plugin pluginReferringToMissingType() throws Exception {
        ClassDesc name = ClassDesc.of("com.skyblockexp.ezclean.command.GeneratedPlugin");
        byte[] bytes = ClassFile.of().build(name, type -> type
                .withFlags(ClassFile.ACC_PUBLIC)
                .withInterfaceSymbols(ClassDesc.of(Plugin.class.getName()))
                .withMethodBody("<init>", MethodTypeDesc.of(ConstantDescs.CD_void), ClassFile.ACC_PUBLIC,
                        code -> code.aload(0)
                                .invokespecial(ConstantDescs.CD_Object, "<init>",
                                        MethodTypeDesc.of(ConstantDescs.CD_void))
                                .return_())
                .withMethodBody("getName", MethodTypeDesc.of(ConstantDescs.CD_String), ClassFile.ACC_PUBLIC,
                        code -> code.ldc("no-such-plugin").areturn())
                .withMethodBody("getEconomy", MethodTypeDesc.of(ClassDesc.of("missing.Economy")),
                        ClassFile.ACC_PUBLIC, code -> code.aconst_null().areturn()));
        Class<?> defined = MethodHandles.lookup().defineClass(bytes);
        return (Plugin) defined.getConstructor().newInstance();
    }
}
