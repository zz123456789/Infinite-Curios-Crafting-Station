import java.io.InputStream;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.EnumMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.jar.JarFile;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** Offline ASM inventory. Does not load scanned classes or execute mod code. */
public class CuriosCalls {
    enum Group { QUERY, LEGACY, SLOTS, WRITE, EL_HELPER, FORGE_READ_UNKNOWN, FORGE_WRITE_UNKNOWN }
    private static final String CURIOS = "top/theillusivec4/curios/";
    private static Group classify(String owner, String method) {
        if (owner.startsWith(CURIOS)) {
            return switch (method) {
                case "findFirstCurio", "findCurios", "isEquipped" -> Group.QUERY;
                case "findEquippedCurio" -> Group.LEGACY;
                case "findCurio", "getEquippedCurios", "getCurios", "getStacksHandler", "getStacks",
                        "getCosmeticStacks", "getStackInSlot" -> Group.SLOTS;
                case "setEquippedCurio", "setStackInSlot", "insertItem", "extractItem" -> Group.WRITE;
                default -> null;
            };
        }
        if (owner.equals("com/aizistral/enigmaticlegacy/handlers/SuperpositionHandler")
                && (method.equals("hasCurio") || method.equals("getCurioStack"))) return Group.EL_HELPER;
        if (owner.startsWith("net/minecraftforge/items/")) {
            return switch (method) {
                case "getStackInSlot" -> Group.FORGE_READ_UNKNOWN;
                case "setStackInSlot", "insertItem", "extractItem" -> Group.FORGE_WRITE_UNKNOWN;
                default -> null;
            };
        }
        return null;
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 3) throw new IllegalArgumentException("jar-directory samples.tsv output-directory [--all]");
        Path input = Path.of(args[0]), output = Files.createDirectories(Path.of(args[2]));
        boolean full = args.length > 3 && args[3].equals("--all");
        try (var summary = new PrintWriter(Files.newBufferedWriter(output.resolve("summary.tsv")));
             var detail = new PrintWriter(Files.newBufferedWriter(output.resolve(full ? "all-calls.tsv" : "examples.tsv")))) {
            summary.print("mod\tclasses");
            for (Group g : Group.values()) summary.print("\t" + g);
            summary.println("\tsha256");
            detail.println("mod\tgroup\tcaller_and_descriptor\ttarget_and_descriptor\tinstruction\tsites");
            for (String row : Files.readAllLines(Path.of(args[1]))) {
                if (row.isBlank() || row.startsWith("#")) continue;
                String[] fields = row.split("\t");
                String label = fields[0];
                Path file = input.resolve(fields[1]);
                var counts = new EnumMap<Group, Integer>(Group.class);
                var hits = new EnumMap<Group, Map<String, Integer>>(Group.class);
                int n = 0;
                try (var jar = new JarFile(file.toFile())) {
                    for (var e : jar.stream().sorted((a,b) -> a.getName().compareTo(b.getName())).toList()) {
                        if (!e.getName().endsWith(".class") || !e.getName().startsWith(fields[2])) continue;
                        n++;
                        try (InputStream in = jar.getInputStream(e)) {
                            ClassReader reader = new ClassReader(in);
                            reader.accept(new ClassVisitor(Opcodes.ASM9) {
                                @Override public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                                    String caller = reader.getClassName() + "." + name + desc;
                                    return new MethodVisitor(Opcodes.ASM9) {
                                        private void add(String owner, String called, String descriptor, String how) {
                                            Group group = classify(owner, called);
                                            if (group == null) return;
                                            counts.merge(group, 1, Integer::sum);
                                            String key = caller + "\t" + owner + "." + called + descriptor + "\t" + how;
                                            hits.computeIfAbsent(group, unused -> new TreeMap<>()).merge(key, 1, Integer::sum);
                                        }
                                        @Override public void visitMethodInsn(int opcode, String owner, String method, String d, boolean itf) {
                                            add(owner, method, d, "invoke");
                                        }
                                        @Override public void visitInvokeDynamicInsn(String name, String desc, Handle bootstrap, Object... values) {
                                            if (!bootstrap.getOwner().equals("java/lang/invoke/LambdaMetafactory")) return;
                                            for (Object value : values) if (value instanceof Handle h) add(h.getOwner(), h.getName(), h.getDesc(), "lambda-target");
                                        }
                                    };
                                }
                            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                        }
                    }
                }
                if (n == 0) throw new IllegalStateException("No owned class files: " + label);
                String sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file)));
                summary.print(label + "\t" + n);
                for (Group g : Group.values()) {
                    summary.print("\t" + counts.getOrDefault(g, 0));
                    int kept = 0;
                    for (var hit : hits.getOrDefault(g, Map.of()).entrySet()) {
                        if (!full && kept++ == 2) break;
                        detail.println(label + "\t" + g + "\t" + hit.getKey() + "\t" + hit.getValue());
                    }
                }
                summary.println("\t" + sha);
            }
        }
    }
}
