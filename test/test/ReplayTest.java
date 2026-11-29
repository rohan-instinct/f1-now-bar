import dev.instinct.f1nowbar.*;
import java.nio.file.*;
public class ReplayTest {
  public static void main(String[] a) throws Exception {
    String d=a[0];
    ReplayEngine e = d.equals("demo") ? Demo.build() : OpenF1.build(new String(Files.readAllBytes(Paths.get("/tmp/dr"+d+".json"))),
      new String(Files.readAllBytes(Paths.get("/tmp/rc"+d+".json"))), new String(Files.readAllBytes(Paths.get("/tmp/pos"+d+".json"))));
    e.reset();
    int n=0; Snapshot prev=null; int changes=0; java.util.Set<String> flags=new java.util.LinkedHashSet<>();
    for (long t=e.startTime(); t<=e.endTime()+1000; t+=Long.parseLong(a[1])*1000) {
      e.advanceTo(t); n++; if(n%3==0) e.clearPeak();  Snapshot s=e.snapshot();
      if(!s.equals(prev)){ changes++; if(prev==null||prev.flag!=s.flag||changes%25==0) System.out.println(((t-e.startTime())/1000)+"s | "+s.title()+" | "+s.text()); prev=s;}
      flags.add(s.flag.name());
    }
    System.out.println("changes="+changes+" flags="+flags);
  }
}
