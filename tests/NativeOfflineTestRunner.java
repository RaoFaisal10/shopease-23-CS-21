import javax.tools.ToolProvider;
import java.nio.file.*;
import java.net.URLClassLoader;
import java.util.*;
public class NativeOfflineTestRunner {
    public static void main(String[] args)throws Exception{
        Path root=Path.of("").toAbsolutePath();
        Path dir=Files.createTempDirectory("shopease-native-tests");
        try {
            Path src=root.resolve("app/src/main/java/pk/edu/nfciet/shopease");
            List<String> flags=new ArrayList<>(List.of("-d",dir.toString()));
            for(String name:List.of("ShopMoney.java","PickupPolicy.java","OrderRecord.java","DeliveryAddress.java","AddressBookData.java","CheckoutPolicy.java","ProfileViewModel.java","AddressPinPolicy.java"))flags.add(src.resolve(name).toString());
            for(String name:List.of("ShopMoneyTest.java","PickupOrderTest.java","StoreFlowTest.java","AddressPinTest.java","stubs/androidx/lifecycle/ViewModel.java"))flags.add(root.resolve("tests").resolve(name).toString());
            if(ToolProvider.getSystemJavaCompiler().run(null,System.out,System.err,flags.toArray(String[]::new))!=0)throw new AssertionError("Compile failed");
            try(URLClassLoader loader=new URLClassLoader(new java.net.URL[]{dir.toUri().toURL()})){
                loader.setDefaultAssertionStatus(true);
                for(String name:List.of("ShopMoneyTest","PickupOrderTest","StoreFlowTest","AddressPinTest"))
                    loader.loadClass("pk.edu.nfciet.shopease."+name).getMethod("main",String[].class).invoke(null,(Object)new String[0]);
            }
        } finally {try(var stream=Files.walk(dir)){for(Path p:stream.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
    }
}
