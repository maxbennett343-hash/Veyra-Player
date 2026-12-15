package com.veyra.nova;
public final class FormatLabelTest {
    private static void eq(Object a,Object b){if(!a.equals(b))throw new AssertionError(a+" != "+b);}
    public static void main(String[] args){
        eq(FormatLabel.label("mp3",false),"MP3");eq(FormatLabel.label("m4a",false),"M4A");
        eq(FormatLabel.label("OTHER",true),"VIDEO");eq(FormatLabel.label(null,false),"AUDIO");
        eq(FormatLabel.label("verylong",false),"AUDIO");eq(FormatLabel.label("<bad>",true),"VIDEO");
        eq(FormatLabel.palette("MP3",false),0);eq(FormatLabel.palette("FLAC",false),1);
        eq(FormatLabel.palette("WAV",false),1);eq(FormatLabel.palette("M4A",false),2);
        eq(FormatLabel.palette("OPUS",false),3);eq(FormatLabel.palette("APE",false),4);
        eq(FormatLabel.palette("MKV",true),5);
        System.out.println("PASS: file format labels and palette groups");
    }
}
