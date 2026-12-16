package legacyconnector.v1_20_1.net.minecraftforge.resource;

/**
 * Forge 1.20.1's {@code ResourcePackLoader} as a script reaches it by name ({@code Java.loadClass("net.minecraftforge.resource.ResourcePackLoader")}):
 * code that names it is mapped to NeoForge's class; a name read at runtime finds this one ({@code Early1201.classForName}).
 */
public final class ResourcePackLoader {
    private ResourcePackLoader() {}

    /** The mod's own resources as a pack (NeoForge answers a resources supplier). */
    public static java.util.Optional<PathPackResources> getPackFor(String modId) {
        var file = net.neoforged.fml.ModList.get().getModFileById(modId);
        return file == null ? java.util.Optional.empty() : java.util.Optional.of(legacyconnector.v1_20_1.ForgeApi1201.createPackForMod(file));
    }

    public static PathPackResources createPackForMod(net.neoforged.neoforgespi.language.IModFileInfo modFileInfo) {
        return legacyconnector.v1_20_1.ForgeApi1201.createPackForMod(modFileInfo);
    }
}
