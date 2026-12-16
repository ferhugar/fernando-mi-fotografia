package com.ferhugar.mifotografia.premium;
import java.util.Locale;
import java.util.regex.*;
/** Translates human-readable starting values, without relying on private Xiaomi APIs. */
final class ProPreset {
 static boolean auto(String s){return s==null||s.trim().isEmpty()||s.toLowerCase(Locale.ROOT).startsWith("auto");}
 static Integer iso(String s){
   if(auto(s))return null;
   Matcher m=Pattern.compile("[0-9]+").matcher(s);
   if(!m.find())throw new IllegalArgumentException("ISO no reconocido. Usa Auto o un número.");
   long n=Long.parseLong(m.group());if(n<1||n>10000000)throw new IllegalArgumentException("ISO fuera de rango.");
   return (int)n;
 }
 static Long exposure(String s){
   if(auto(s))return null;
   String t=s.trim().replace(',','.');
   Matcher m=Pattern.compile("([0-9]+(?:\\.[0-9]+)?)(?:\\s*/\\s*([0-9]+(?:\\.[0-9]+)?))?").matcher(t);
   if(!m.find())throw new IllegalArgumentException("Obturación no reconocida. Usa Auto, 1/250 s o 2 s.");
   double x=Double.parseDouble(m.group(1)), d=m.group(2)==null?1:Double.parseDouble(m.group(2));
   double ns=x/d*1e9;if(!Double.isFinite(ns)||ns<1||ns>600e9)throw new IllegalArgumentException("Obturación fuera de rango.");
   return Math.round(ns);
 }
 static double ev(String s){
   if(auto(s))return 0;
   Matcher m=Pattern.compile("[-+]?[0-9]+(?:[.,][0-9]+)?").matcher(s.replace('−','-'));
   if(!m.find())throw new IllegalArgumentException("EV no reconocido.");
   return Double.parseDouble(m.group().replace(',','.'));
 }
 static Integer kelvin(String s){
   if(auto(s))return null;
   Matcher m=Pattern.compile("[0-9]{4,5}").matcher(s);
   if(!m.find())return null;
   int t=Integer.parseInt(m.group());return Math.max(1000,Math.min(15000,t));
 }
 static String shutterText(long ns){
   double sec=ns/1e9;
   return sec<1?"1/"+Math.round(1/sec)+" s":String.format(Locale.ROOT,"%.2f s",sec);
 }
}
