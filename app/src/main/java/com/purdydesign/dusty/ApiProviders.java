package com.purdydesign.dusty;

final class ApiProviders {
 static ApiProvider find(String id){
  if("openai".equals(id))return new OpenAiProvider();
  if("gemini".equals(id))return new GeminiApiProvider();
  if("claude".equals(id))return new ClaudeApiProvider();
  if("grok".equals(id))return new GrokApiProvider();
  if("perplexity".equals(id))return new PerplexityApiProvider();
  return null;
 }
}
