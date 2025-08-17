package fun.milkyway.zAhMigrator;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.io.BukkitObjectInputStream;
import org.bukkit.util.io.BukkitObjectOutputStream;

public class Base64ItemStack {
    public Base64ItemStack() {
    }

    public static String encode(ItemStack itemStack) {
        Base64.Encoder base64Encoder = Base64.getEncoder();

        try {
            var byteArrayOutputStream = new ByteArrayOutputStream();
            var gzipOutputStream = new GZIPOutputStream(byteArrayOutputStream);
            var bukkitObjectOutputStream = new BukkitObjectOutputStream(gzipOutputStream);
            bukkitObjectOutputStream.writeObject(itemStack);
            bukkitObjectOutputStream.close();
            return base64Encoder.encodeToString(byteArrayOutputStream.toByteArray());
        } catch (IOException exception) {
            exception.printStackTrace();
            return null;
        }
    }

    public static ItemStack decode(String encodedItemStack) {
        Base64.Decoder base64Decoder = Base64.getDecoder();

        try {
            byte[] bytes = base64Decoder.decode(encodedItemStack);
            var byteArrayInputStream = new ByteArrayInputStream(bytes);
            var gzipInputStream = new GZIPInputStream(byteArrayInputStream);
            var bukkitObjectInputStream = new BukkitObjectInputStream(gzipInputStream);
            var itemStack = (ItemStack) (bukkitObjectInputStream).readObject();
            bukkitObjectInputStream.close();
            return itemStack;
        } catch (ClassNotFoundException | IOException var7) {
            ((Exception)var7).printStackTrace();
            return null;
        }
    }
}
