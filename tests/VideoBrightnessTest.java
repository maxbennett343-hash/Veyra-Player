package com.veyra.nova;
public class VideoBrightnessTest {
 static int count;
 static void eq(float expected,float actual){count++;if(Math.abs(expected-actual)>0.00001f)throw new AssertionError(expected+" != "+actual);}
 public static void main(String[] args){
  eq(-1,VideoBrightness.normalize(-1));eq(-1,VideoBrightness.normalize(-100));
  eq(2,VideoBrightness.normalize(0));eq(2,VideoBrightness.normalize(1));eq(100,VideoBrightness.normalize(200));
  eq(.14f,VideoBrightness.windowValue(14,false));eq(-1f,VideoBrightness.windowValue(14,true));
  eq(.14f,VideoBrightness.windowValue(14,false));eq(-1f,VideoBrightness.windowValue(-1,false));
  for(int i=2;i<=100;i++){eq(i,VideoBrightness.normalize(i));eq(i/100f,VideoBrightness.windowValue(i,false));eq(-1f,VideoBrightness.windowValue(i,true));}
  for(int i=-100;i<=200;i++){eq(Math.max(2,Math.min(100,i)),VideoBrightness.manual(i));}
  System.out.println("PASS: "+count+" assertions (brightness value and PiP policy)");
 }
}
