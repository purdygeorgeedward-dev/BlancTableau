package com.purdydesign.dusty;

final class ApiProviders {
 static ApiProvider find(String id){
  if("openai".equals(id))return new OpenAiProvider();
  return null;
 }
}
