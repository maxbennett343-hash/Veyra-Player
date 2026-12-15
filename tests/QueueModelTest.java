package com.veyra.nova;
import java.util.*;
public class QueueModelTest {
 static int count;
 static void eq(Object expected,Object actual){count++;if(!Objects.equals(expected,actual))throw new AssertionError("Expected "+expected+", got "+actual);}
 public static void main(String[] args){
  QueueModel<String> q=new QueueModel<>();Random rng=new Random(42);
  eq(null,q.current());eq(-1,q.selected());eq(null,q.shift(1,true,0,false,rng));
  q.replace(Arrays.asList("A","B","C"),1);eq("B",q.current());eq(1,q.selected());
  q.insert("D",true);eq(Arrays.asList("A","B","D","C"),q.snapshot());eq("D",q.shift(1,false,0,false,rng));
  q.insert("E",false);eq(Arrays.asList("A","B","D","C","E"),q.snapshot());
  eq("E",q.select(4));eq(null,q.shift(1,true,0,false,rng));eq("E",q.current());
  eq("A",q.shift(1,true,1,false,rng));eq("A",q.shift(1,true,2,false,rng));
  eq("E",q.shift(-1,false,0,false,rng));eq(null,q.select(-1));eq(null,q.select(100));eq("E",q.current());
  for(int n=0;n<100;n++){String previous=q.current();String next=q.shift(1,false,0,true,rng);eq(false,previous.equals(next));}
  List<String> snapshot=q.snapshot();snapshot.clear();eq(5,q.snapshot().size());
  q.replace(Collections.emptyList(),9);eq(null,q.current());eq(-1,q.selected());q.insert("X",true);eq("X",q.current());
  eq("X",q.shift(1,false,0,true,rng));q.replace(Arrays.asList("A","B"),100);eq("B",q.current());
  q.replace(Arrays.asList("A","B","C"),0);q.insert("X",true);q.insert("Y",true);eq("Y",q.shift(1,true,0,true,rng));eq("X",q.shift(1,true,0,true,rng));
  System.out.println("PASS: "+count+" assertions (queue model)");
 }
}
