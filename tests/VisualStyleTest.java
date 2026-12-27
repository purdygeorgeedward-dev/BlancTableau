package com.purdydesign.dusty;

public final class VisualStyleTest {
 private static int checks;
 private static void check(boolean b) {
  checks++;
  if (!b) throw new AssertionError("VisualStyle check " + checks);
 }
 public static void main(String[] args) {
  check(VisualStyle.PALETTE_NAMES.length == 4);
  for (int i = 0; i < VisualStyle.PALETTE_NAMES.length; i++) {
   String fg = VisualStyle.paletteText(i), bg = VisualStyle.paletteBackground(i);
   check(VisualStyle.paletteName(fg,bg).equals(VisualStyle.PALETTE_NAMES[i]));
   check(VisualStyle.color(fg).equals(fg));
   check(VisualStyle.color(bg).equals(bg));
   for (String prefix : new String[]{"","claude.","gemini."}) {
    String css = VisualStyle.css(prefix,"",fg,bg);
    if (i == 0) check(css.isEmpty());
    else {
     check(css.contains("background-color:" + bg + "!important"));
     check(css.contains("color:" + fg + "!important"));
    }
   }
  }
  check(VisualStyle.paletteText(3).equals("#382C21"));
  check(VisualStyle.paletteBackground(3).equals("#D8C9B5"));
  check(VisualStyle.paletteName("#123456","#FFFFFF").equals("Custom"));
  check(VisualStyle.rgb(0,0,0).equals("#000000"));
  check(VisualStyle.rgb(255,255,255).equals("#FFFFFF"));
  check(VisualStyle.rgb(1,16,254).equals("#0110FE"));
  check(VisualStyle.rgb(-1,256,128).equals("#00FF80"));
  for (int x=0;x<=255;x++) {
   String rgb=VisualStyle.rgb(x,255-x,x);
   check(VisualStyle.color(rgb).equals(rgb));
   check(Integer.parseInt(rgb.substring(1,3),16)==x);
   check(Integer.parseInt(rgb.substring(3,5),16)==255-x);
  }
  check(VisualStyle.color("bad").isEmpty());
  check(VisualStyle.color("#deAd00").equals("#DEAD00"));
  check(VisualStyle.css("invalid.","serif","#000000","#FFFFFF").isEmpty());
  check(VisualStyle.css("","serif","","").contains("font-family:serif"));
  for (String prefix : new String[]{"","claude.","gemini."}) {
   String css=VisualStyle.css(prefix,"serif","#382C21","#D8C9B5",true);
   check(css.contains("background-color:transparent!important"));
   check(css.contains("background-image:none!important"));
   check(css.contains("html, body"));
   check(css.contains("color:#382C21!important"));
   check(css.contains("font-family:serif!important"));
   check(!css.contains("background-color:#D8C9B5"));
   check(!css.contains("url("));
   check(!VisualStyle.css(prefix,"serif","#382C21","#D8C9B5",false).contains("background-color:transparent"));
  }
  check(VisualStyle.css("invalid.","","","",true).isEmpty());
  check(VisualStyle.zoom("400")==300 && VisualStyle.zoom("0")==50);
  check(VisualStyle.zoom("bad")==100);
  System.out.println("VisualStyle: " + checks + " assertions passed");
 }
}
