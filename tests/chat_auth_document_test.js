const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const guardSource = fs.readFileSync('app/src/main/assets/dusty-chat-auth-guard.js','utf8');
const base = 'https://chatgpt.com/';
const el = (label = '', show = true, inMessage = false) => ({
  textContent: label, getAttribute: () => null,
  getClientRects: () => show ? [{}] : [],
  closest: () => inMessage ? {} : null
});
function run({url=base, expected=base, fields=[], controls=[], chat=true, body=true, ready='complete'}={}) {
  const doc = {readyState:ready,body:body ? {} : null,
    querySelectorAll: q=>q.startsWith('input') ? fields : controls,
    querySelector: ()=>chat ? {} : null};
  const context = vm.createContext({URL,location:new URL(url),document:doc,getComputedStyle:()=>({visibility:'visible'})});
  return vm.runInContext(guardSource,context)(expected);
}
const cases = [
 [{},true],[{chat:false},false],[{body:false},false],[{ready:'loading'},false],
 [{controls:[el('Log in')]},false],[{controls:[el('Sign up')]},false],
 [{controls:[el('Continue with Google')]},false],[{fields:[el()]},false],
 [{fields:[el('',false)]},true],[{controls:[el('Log in',false)]},true],
 [{controls:[el('Log in',true,true)]},true],
 [{url:'https://auth.openai.com/authorize'},false],
 [{url:'https://chatgpt.com/c/1',expected:base},false],
 [{url:'https://chatgpt.com/c/1',expected:'https://chatgpt.com/c/1',chat:false},true],
 [{url:'https://chatgpt.com/library',expected:'https://chatgpt.com/library',chat:false},true],
 [{url:'https://chatgpt.com/codex',expected:'https://chatgpt.com/codex',controls:[el('Sign in')]},false],
 [{url:'https://evil.test/',expected:'https://evil.test/'},false],
];
cases.forEach(([args,want],i)=>assert.equal(run(args),want,'case '+i));
console.log(cases.length+' ChatGPT document/auth guard checks passed.');
