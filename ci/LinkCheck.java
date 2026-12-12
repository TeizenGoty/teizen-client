import java.lang.classfile.*;
import java.lang.classfile.constantpool.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/**
 * Prüft, ob jeder Aufruf/Feldzugriff unserer Klassen in einer anderen Minecraft-Version noch existiert.
 * Aufruf: java ci/LinkCheck.java <unsere-Klassen-Ordner[:weitere]> <Klassenpfad der Ziel-Version>
 * Ausgabe: fehlende Klassen/Methoden/Felder mit der Stelle, die sie benutzt.
 */
public class LinkCheck {
    record Cls(String sup, List<String> itf, Set<String> fields, Set<String> methods) {}

    static final Map<String, Cls> INDEX = new HashMap<>();

    static void indexBytes(byte[] b) {
        try {
            ClassModel cm = ClassFile.of().parse(b);
            Set<String> f = new HashSet<>(), m = new HashSet<>();
            for (FieldModel fm : cm.fields()) f.add(fm.fieldName().stringValue() + ":" + fm.fieldType().stringValue());
            for (MethodModel mm : cm.methods()) m.add(mm.methodName().stringValue() + mm.methodType().stringValue());
            List<String> itf = new ArrayList<>();
            for (ClassEntry ce : cm.interfaces()) itf.add(ce.asInternalName());
            INDEX.putIfAbsent(cm.thisClass().asInternalName(), new Cls(cm.superclass().map(ClassEntry::asInternalName).orElse(null), itf, f, m));
        } catch (Throwable ignored) {}
    }

    static void indexPath(String p) throws Exception {
        Path path = Paths.get(p);
        if (!Files.exists(path)) return;
        if (Files.isDirectory(path)) {
            try (var s = Files.walk(path)) { for (Path c : s.filter(x -> x.toString().endsWith(".class")).toList()) indexBytes(Files.readAllBytes(c)); }
        } else if (p.endsWith(".jar")) {
            try (ZipFile z = new ZipFile(path.toFile())) {
                for (var en = z.entries(); en.hasMoreElements(); ) {
                    ZipEntry e = en.nextElement();
                    if (e.getName().endsWith(".class") && !e.getName().startsWith("META-INF/versions")) indexBytes(z.getInputStream(e).readAllBytes());
                    else if (e.getName().startsWith("META-INF/jars/") && e.getName().endsWith(".jar")) {
                        // verschachtelte Jars (Fabric API Module)
                        Path tmp = Files.createTempFile("nested", ".jar");
                        Files.write(tmp, z.getInputStream(e).readAllBytes());
                        indexPath(tmp.toString());
                    }
                }
            }
        }
    }

    static boolean relevant(String owner) {
        return owner.startsWith("net/minecraft/") || owner.startsWith("com/mojang/") || owner.startsWith("net/fabricmc/");
    }

    /** Feld/Methode in der Klasse oder ihren Oberklassen/Interfaces? null = Klasse unbekannt (JDK o.ä.). */
    static Boolean has(String owner, String key, boolean field, Set<String> seen) {
        if (owner == null || !seen.add(owner)) return false;
        Cls c = INDEX.get(owner);
        if (c == null) return relevant(owner) ? false : jdkHas(owner, key, field);
        if ((field ? c.fields : c.methods).contains(key)) return true;
        if (Boolean.TRUE.equals(has(c.sup, key, field, seen))) return true;
        for (String i : c.itf) if (Boolean.TRUE.equals(has(i, key, field, seen))) return true;
        return false;
    }

    static String d(Class<?> t) {
        if (t.isArray()) return "[" + d(t.getComponentType());
        if (t == void.class) return "V"; if (t == int.class) return "I"; if (t == long.class) return "J"; if (t == boolean.class) return "Z";
        if (t == float.class) return "F"; if (t == double.class) return "D"; if (t == byte.class) return "B"; if (t == char.class) return "C"; if (t == short.class) return "S";
        return "L" + t.getName().replace('.', '/') + ";";
    }

    /** Java-Grundklasse (Object, Record, Enum ...): Mitglied per Reflection suchen. */
    static boolean jdkHas(String owner, String key, boolean field) {
        try {
            for (Class<?> c = Class.forName(owner.replace('/', '.')); c != null; c = c.getSuperclass()) {
                if (field) { for (var f : c.getDeclaredFields()) if ((f.getName() + ":" + d(f.getType())).equals(key)) return true; }
                else {
                    for (var m : c.getDeclaredMethods()) {
                        StringBuilder b = new StringBuilder(m.getName()).append('(');
                        for (Class<?> p : m.getParameterTypes()) b.append(d(p));
                        if (key.equals(b.append(')').append(d(m.getReturnType())).toString())) return true;
                    }
                    if (key.startsWith("<init>")) return true;
                }
                for (Class<?> i : c.getInterfaces()) if (jdkHas(i.getName().replace('.', '/'), key, field)) return true;
            }
        } catch (Throwable t) { return true; } // unbekannt -> nicht melden
        return false;
    }

    public static void main(String[] a) throws Exception {
        for (String p : a[1].split(":")) indexPath(p);
        System.out.println("Klassen im Ziel: " + INDEX.size());
        TreeMap<String, TreeSet<String>> missing = new TreeMap<>();
        int ours = 0;
        for (String dir : a[0].split(":")) {
            Path root = Paths.get(dir);
            if (!Files.isDirectory(root)) continue;
            List<Path> files;
            try (var s = Files.walk(root)) { files = s.filter(x -> x.toString().endsWith(".class")).toList(); }
            for (Path f : files) {
                String rel = root.relativize(f).toString();
                if (rel.contains("/mixin/")) continue; // Mixins prüft Mixin selbst beim Start
                ClassModel cm = ClassFile.of().parse(Files.readAllBytes(f));
                String me = cm.thisClass().asInternalName();
                ours++;
                for (PoolEntry pe : cm.constantPool()) {
                    String owner, key, what; boolean field;
                    if (pe instanceof FieldRefEntry r) { owner = r.owner().asInternalName(); key = r.name().stringValue() + ":" + r.type().stringValue(); field = true; what = "Feld"; }
                    else if (pe instanceof MethodRefEntry r) { owner = r.owner().asInternalName(); key = r.name().stringValue() + r.type().stringValue(); field = false; what = "Methode"; }
                    else if (pe instanceof InterfaceMethodRefEntry r) { owner = r.owner().asInternalName(); key = r.name().stringValue() + r.type().stringValue(); field = false; what = "Methode"; }
                    else if (pe instanceof ClassEntry ce) {
                        String n = ce.asInternalName();
                        while (n.startsWith("[")) n = n.substring(1);
                        if (n.startsWith("L") && n.endsWith(";")) n = n.substring(1, n.length() - 1);
                        if (relevant(n) && !INDEX.containsKey(n)) missing.computeIfAbsent("Klasse fehlt: " + n, k -> new TreeSet<>()).add(me);
                        continue;
                    } else continue;
                    if (owner.startsWith("[") || !relevant(owner)) continue;
                    if (!INDEX.containsKey(owner)) { missing.computeIfAbsent("Klasse fehlt: " + owner, k -> new TreeSet<>()).add(me); continue; }
                    Boolean ok = has(owner, key, field, new HashSet<>());
                    if (Boolean.FALSE.equals(ok)) missing.computeIfAbsent(what + " fehlt: " + owner + "." + key, k -> new TreeSet<>()).add(me);
                }
            }
        }
        System.out.println("Unsere Klassen: " + ours + ", fehlende Bezüge: " + missing.size());
        for (var e : missing.entrySet()) System.out.println(e.getKey() + "   <- " + String.join(", ", e.getValue()).replace("dev/teizen/client/", ""));
    }
}
