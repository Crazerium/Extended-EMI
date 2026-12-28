package dev.emi.emi.platform.forge;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Objects;

import dev.emi.emi.runtime.EmiLog;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLLoader;

public final class GtoMultiblockCache {
	private static final int MAX_FILE_BYTES = 2 * 1024 * 1024;

	private GtoMultiblockCache() {
	}

	// Run on GTOCore's client init worker before either of the two preview caches is read.
	public static void check() {
		try {
			if (!FMLLoader.isProduction() || !hasVersion("gtocore", "0.5.6-beta") || !hasVersion("gtolib", "26.7.4")) {
				return;
			}
			var root = ((File) Class.forName("com.gtolib.GTOCore").getMethod("getFile").invoke(null)).toPath();
			var cache = root.resolve("cache");
			var directory = cache.resolve("multiblock");
			if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS) || !Files.isDirectory(cache, LinkOption.NOFOLLOW_LINKS)
					|| !Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) {
				return;
			}

			// Use the same selection as Data.clientInit(), leaving other files and old backups alone.
			var registry = Class.forName("com.gregtechceu.gtceu.api.registry.GTRegistries").getField("MACHINES").get(null);
			var multiblock = Class.forName("com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition");
			var preview = multiblock.getMethod("isRenderXEIPreview");
			var getName = multiblock.getMethod("getName");
			for (Object machine : (Iterable<?>) registry.getClass().getMethod("values").invoke(registry)) {
				if (multiblock.isInstance(machine) && (boolean) preview.invoke(machine)) {
					String name = (String) getName.invoke(machine);
					if (name.matches("[a-z0-9_-]+")) {
						checkFile(directory.resolve(name), false);
						checkFile(directory.resolve(name + "_parts"), true);
					}
				}
			}
		} catch (ReflectiveOperationException | RuntimeException e) {
			EmiLog.LOG.warn("Could not check the GTOCore multiblock cache", e);
		}
	}

	private static boolean hasVersion(String mod, String version) {
		return ModList.get().getModContainerById(mod)
			.map(container -> version.equals(container.getModInfo().getVersion().toString())).orElse(false);
	}

	static void checkFile(Path file, boolean parts) {
		try {
			var before = Files.readAttributes(file, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
			if (!before.isRegularFile()) {
				return;
			}
			if (before.size() > MAX_FILE_BYTES) {
				EmiLog.warn("Skipping oversized GTOCore cache file " + file.getFileName() + " (" + before.size() + " bytes)");
				return;
			}
			byte[] data;
			try (var input = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
				data = input.readNBytes((int) before.size() + 1);
			}
			if (data.length != before.size() || isValidResourceLocation(data, parts)) {
				return;
			}

			// Another instance may be rebuilding the file. Only move the snapshot we checked.
			var after = Files.readAttributes(file, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
			if (!after.isRegularFile() || before.size() != after.size() || !before.lastModifiedTime().equals(after.lastModifiedTime())
					|| !Objects.equals(before.fileKey(), after.fileKey())) {
				return;
			}
			var backup = file.resolveSibling(file.getFileName() + ".corrupt-" + System.currentTimeMillis());
			Files.move(file, backup);
			EmiLog.warn("Invalid GTOCore multiblock cache saved as " + backup.getFileName()
				+ ". GTOCore will regenerate " + file.getFileName());
		} catch (NoSuchFileException ignored) {
			// GTOCore builds missing entries itself.
		} catch (IOException e) {
			EmiLog.LOG.warn("Could not inspect or move GTOCore cache file {}", file.getFileName(), e);
		}
	}

	// GTOLib 26.7.4 writes nested lists of stacks (preview pages) or item IDs (alternative parts).
	// Decode from memory so disk errors never look like invalid data. Don't allocate lists from untrusted sizes.
	static boolean isValidResourceLocation(byte[] data, boolean parts) {
		var input = new DataInputStream(new ByteArrayInputStream(data));
		try {
			int groups = readVarInt(input);
			// MultiblockInfoEmiRecipe needs page zero. The alternatives list may legitimately be empty.
			if (!parts && groups == 0) {
				return false;
			}
			for (int i = 0; i < groups; i++) {
				int size = readVarInt(input);
				if (parts && size < 2) {
					return false;
				}
				for (int j = 0; j < size; j++) {
					if (!parts && readVarInt(input) == 0) {
						return false;
					}
					String namespace = input.readUTF();
					String path = input.readUTF();
					if (namespace.isEmpty() || path.isEmpty() || !ResourceLocation.isValidResourceLocation(namespace + ":" + path)) {
						return false;
					}
					if (!parts && !readStackTag(input)) {
						return false;
					}
				}
			}
			return input.read() == -1;
		} catch (IOException invalidData) {
			return false;
		}
	}

	private static boolean readStackTag(DataInputStream input) throws IOException {
		int hasTag = input.readUnsignedByte();
		if (hasTag != 1) {
			return hasTag == 0;
		}
		try {
			NbtIo.read(input, new NbtAccounter(MAX_FILE_BYTES));
			return true;
		} catch (RuntimeException invalidTag) {
			// Minecraft can wrap malformed NBT in an unchecked exception.
			return false;
		}
	}

	private static int readVarInt(DataInputStream input) throws IOException {
		int value = 0;
		for (int shift = 0; ; shift += 7) {
			int b = input.readUnsignedByte();
			if ((shift == 28 && b > 7) || (shift > 0 && b == 0)) {
				throw new IOException("Invalid GTOCore cache length");
			}
			value |= (b & 127) << shift;
			if (b < 128) {
				return value;
			}
		}
	}
}
