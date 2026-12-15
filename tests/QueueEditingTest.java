package com.veyra.nova;
import java.util.*;
public class QueueEditingTest {
 static int count;
 static void eq(Object expected,Object actual){count++;if(!Objects.equals(expected,actual))throw new AssertionError("Expected "+expected+", got "+actual);}
 public static void main(String[] args){
  QueueModel<String> q=new QueueModel<>();q.replace(Arrays.asList("A","B","C","D"),1);
  eq(true,q.move(0,3));eq(Arrays.asList("B","C","D","A"),q.snapshot());eq("B",q.current());eq(0,q.selected());
  eq(true,q.move(3,0));eq("B",q.current());eq(1,q.selected());
  eq(true,q.move(1,3));eq("B",q.current());eq(3,q.selected());
  eq(false,q.remove(3));eq(true,q.remove(0));eq("B",q.current());eq(2,q.selected());
  eq(false,q.move(-1,0));eq(false,q.move(0,9));eq(false,q.remove(9));
  eq(true,q.move(2,0));eq("B",q.current());eq(0,q.selected());eq("C",q.shift(1,false,0,false,new Random(1)));
  Random rng=new Random(42);
  for(int n=0;n<200;n++){
   int len=2+rng.nextInt(20),active=rng.nextInt(len);List<Integer> items=new ArrayList<>();for(int i=0;i<len;i++)items.add(i);
   QueueModel<Integer> model=new QueueModel<>();model.replace(items,active);int from=rng.nextInt(len),to=rng.nextInt(len);
   boolean moved=model.move(from,to);eq(from!=to,moved);eq(active,model.current());eq(len,model.snapshot().size());
   int remove=rng.nextInt(len);boolean ok=remove!=model.selected();eq(ok,model.remove(remove));eq(active,model.current());
  }
  System.out.println("PASS: "+count+" assertions (queue editing)");
 }
}
