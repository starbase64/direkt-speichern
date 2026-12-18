package com.stepanic.mobilephoneproxy;
public class ProxyState {
 public static final ProxyState INSTANCE=new ProxyState();
 public void log(String s) { System.out.println(s); }
}
