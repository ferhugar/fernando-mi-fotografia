package com.ferhugar.mifotografia.premium;
public final class ProPresetTest {
  static void check(boolean yes){if(!yes)throw new AssertionError();}
  public static void main(String[] args){
    check(ProPreset.iso("50–100")==50);
    check(ProPreset.iso("Auto")==null);
    check(ProPreset.iso("400–1600")==400);
    check(ProPreset.exposure("1/1000 s")==1000000L);
    check(ProPreset.exposure("1/250 s")==4000000L);
    check(ProPreset.exposure("1–4 s")==1000000000L);
    check(ProPreset.exposure("10–30 s")==10000000000L);
    check(ProPreset.exposure("1/30 s o más lento")==33333333L);
    check(ProPreset.exposure("2,5 s")==2500000000L);
    check(ProPreset.exposure("Auto")==null);
    check(ProPreset.kelvin("3500–4500 K")==3500);
    check(ProPreset.kelvin("Auto")==null);
    check(ProPreset.ev("-1,3")==-1.3);
    check(ProPreset.shutterText(4000000L).equals("1/250 s"));
    try{ProPreset.exposure("1/0");throw new AssertionError();}catch(IllegalArgumentException expected){}
    System.out.println("Interpretación de parámetros Pro verificada.");
  }
}
