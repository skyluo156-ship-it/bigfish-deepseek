package net.sky.fish;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;
import java.io.*;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Separate, authenticated files. Only the app's Android Keystore entry can open them. */
final class Vault {
    private static final String ALIAS="bigfish.private.v1";
    private final File root;
    Vault(Context c) {root=c.getNoBackupFilesDir();}
    private SecretKey getKey() throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if(ks.containsAlias(ALIAS)) return (SecretKey)ks.getKey(ALIAS,null);
        KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build());
        return gen.generateKey();
    }
    private AtomicFile file(String name) {return new AtomicFile(new File(root,name+".bin"));}
    synchronized String read(String name) throws Exception {
        byte[] data;
        try {data=file(name).readFully();} catch(FileNotFoundException e) {return "";}
        if(data.length<28) throw new IOException();
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,getKey(),new GCMParameterSpec(128,data,0,12));
        cipher.updateAAD(name.getBytes(UTF_8));
        return new String(cipher.doFinal(data,12,data.length-12),UTF_8);
    }
    synchronized void write(String name,String value) throws Exception {
        AtomicFile f=file(name);
        if(value.isEmpty()) { f.delete(); return; }
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE,getKey());
        c.updateAAD(name.getBytes(UTF_8));
        byte[] enc=c.doFinal(value.getBytes(UTF_8)), iv=c.getIV();
        if(iv.length!=12) throw new IOException();
        FileOutputStream o=f.startWrite();
        try {o.write(iv); o.write(enc); f.finishWrite(o);}
        catch(Exception e) {f.failWrite(o); throw e;}
    }
}
