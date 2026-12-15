package com.veyra.nova;
/** Standalone regression test; Android classes are represented by narrow test doubles. */
public class VideoResumeRegressionTest {
 static class Player { static final int STATE_ENDED=4; }
 static class PlaybackService { static int suspends; static void suspendForVideo(){suspends++;} }
 static class FakePlayer { int state=3, preparations, seeks; long position=57; boolean play; Object error;
  int getPlaybackState(){return state;} Object getPlayerError(){return error;}
  void seekTo(long p){position=p;seeks++;} void prepare(){preparations++;error=null;}
  void setPlayWhenReady(boolean value){play=value;}
 }
 FakePlayer player; boolean stopped,ended; int publications;
 void publish(){publications++;}
 // BEGIN production method snapshot (checked against actual source by packaging validation)
 public void resumePlayback(){if(player==null||stopped)return;PlaybackService.suspendForVideo();
        if(player.getPlaybackState()==Player.STATE_ENDED){ended=false;player.seekTo(0);}
        if(player.getPlayerError()!=null)player.prepare();player.setPlayWhenReady(true);publish();}
 // END production method snapshot
 static int count;
 static void check(boolean value){count++;if(!value)throw new AssertionError("check "+count);}
 public static void main(String[] args){
  VideoResumeRegressionTest t=new VideoResumeRegressionTest();t.resumePlayback();check(t.publications==0);check(PlaybackService.suspends==0);
  t.player=new FakePlayer();t.stopped=true;t.resumePlayback();check(!t.player.play);check(t.publications==0);
  t.stopped=false;t.resumePlayback();check(t.player.play);check(t.player.position==57);check(t.player.seeks==0);check(t.publications==1);check(PlaybackService.suspends==1);
  t.player.play=false;t.player.state=Player.STATE_ENDED;t.ended=true;t.resumePlayback();check(t.player.play);check(!t.ended);check(t.player.position==0);check(t.player.seeks==1);
  t.player.state=3;t.player.position=42;t.player.error=new Object();t.player.play=false;t.resumePlayback();check(t.player.preparations==1);check(t.player.play);check(t.player.position==42);check(t.publications==3);
  System.out.println("PASS: "+count+" assertions (video resume method with test doubles)");
 }
}
