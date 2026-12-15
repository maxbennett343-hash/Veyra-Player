package com.veyra.nova;
public class PlaybackPolicyTest {
 static int count;
 static void eq(Object expected,Object actual){count++;if(!java.util.Objects.equals(expected,actual))throw new AssertionError(expected+" != "+actual);}
 public static void main(String[] args){
  for(boolean finishing:new boolean[]{false,true})for(boolean config:new boolean[]{false,true})for(boolean pip:new boolean[]{false,true})for(boolean pause:new boolean[]{false,true}){
   PlaybackPolicy.Exit expected=finishing&&!config?PlaybackPolicy.Exit.STOP:config||pip||!pause?PlaybackPolicy.Exit.KEEP:PlaybackPolicy.Exit.PAUSE;
   eq(expected,PlaybackPolicy.videoExit(finishing,config,pip,pause));
  }
  for(boolean playing:new boolean[]{false,true})for(boolean pause:new boolean[]{false,true})for(boolean enabled:new boolean[]{false,true})for(boolean pip:new boolean[]{false,true})
   eq(playing&&!pause&&enabled&&!pip,PlaybackPolicy.autoPip(playing,pause,enabled,pip));
  eq(false,PlaybackPolicy.pauseMusic(true,false));eq(false,PlaybackPolicy.pauseMusic(false,true));eq(true,PlaybackPolicy.pauseMusic(true,true));eq(false,PlaybackPolicy.pauseMusic(false,false));
  System.out.println("PASS: "+count+" assertions (background/PiP policy)");
 }
}
