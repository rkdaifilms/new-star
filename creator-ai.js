(()=>{"use strict";
const $=id=>document.getElementById(id);
const db=()=>window.supabaseClient||window.cloudClient;
const SUPPORTED_LANGUAGES={hi:"Hindi",ne:"Nepali",en:"English",zh:"Chinese (Simplified)",es:"Spanish",fr:"French",ar:"Arabic",ja:"Japanese",de:"German",ru:"Russian",pt:"Portuguese",it:"Italian",ko:"Korean",tr:"Turkish",bn:"Bengali",ur:"Urdu",id:"Indonesian",vi:"Vietnamese",th:"Thai",fa:"Persian",sw:"Swahili",nl:"Dutch",pl:"Polish",uk:"Ukrainian",el:"Greek"};
function selectedAppLanguage(){try{const p=JSON.parse(localStorage.getItem("newstar_preferences")||"{}");return Object.prototype.hasOwnProperty.call(SUPPORTED_LANGUAGES,p.language)?p.language:"hi";}catch(_){return "hi";}}
const uiText=(key,fallback)=>window.NewStarTranslations?.[selectedAppLanguage()]?.[key]||fallback;

const log=$("chat-log"),prompt=$("prompt"),send=$("send"),voice=$("voice"),stopVoice=$("stop-voice"),status=$("gateway-status"),voiceStatus=$("voice-status"),notice=$("notice");
let history=[],busy=false,recorder=null,stream=null,chunks=[],recording=false,pendingSendAfterTranscription=false,lastLanguage="en";
const langMap={"ह":"hi","अ":"hi","क":"hi","ख":"hi","ग":"hi","घ":"hi","च":"hi","ज":"hi","ट":"hi","ड":"hi","त":"hi","द":"hi","न":"hi","प":"hi","ब":"hi","म":"hi","य":"hi","र":"hi","ल":"hi","व":"hi","श":"hi","स":"hi","क्ष":"hi","ज्ञ":"hi","ँ":"hi","ं":"hi","ः":"hi","ि":"hi","ा":"hi","े":"hi","ो":"hi","्":"hi","़":"hi","়":"bn","অ":"bn","আ":"bn","ই":"bn","উ":"bn","এ":"bn","ও":"bn","ক":"bn","খ":"bn","গ":"bn","চ":"bn","জ":"bn","ট":"bn","ড":"bn","ত":"bn","দ":"bn","ন":"bn","প":"bn","ব":"bn","ম":"bn","য":"bn","র":"bn","ল":"bn","শ":"bn","স":"bn","ং":"bn","ঃ":"bn","ા":"gu","ક":"gu","મ":"gu","ત":"gu","પ":"gu","ર":"gu","ન":"gu","અ":"gu","આ":"gu","ಕ":"kn","ತ":"kn","ನ":"kn","ಮ":"kn","ಪ":"kn","ಅ":"kn","ആ":"ml","ക":"ml","മ":"ml","ന":"ml","പ":"ml","த":"ta","ம":"ta","ந":"ta","ப":"ta","அ":"ta","త":"te","మ":"te","న":"te","క":"te","అ":"te","ಅ":"kn","ಅ":"kn","ಕ":"kn","ಮ":"kn","ತ":"kn","ಪ":"kn","ಯ":"kn","ಖ":"kn","ก":"th","ข":"th","ค":"th","ง":"th","จ":"th","ส":"th","ร":"th","ม":"th","ย":"th","ว":"th","ه":"ar","ا":"ar","ل":"ar","م":"ar","ن":"ar","ي":"ar","ع":"ar","ك":"ar","و":"ar","پ":"fa","چ":"fa","ژ":"fa","گ":"fa","ی":"fa","ا":"fa","ب":"fa","ت":"fa","ث":"fa","ج":"fa","ح":"fa","خ":"fa","د":"fa","ر":"fa","ز":"fa","س":"fa","ش":"fa","ص":"fa","ض":"fa","ط":"fa","ظ":"fa","ع":"fa","غ":"fa","ف":"fa","ق":"fa","ک":"fa","ل":"fa","م":"fa","ن":"fa","و":"fa","ھ":"ur","ے":"ur","ٹ":"ur","ڈ":"ur","ڑ":"ur","ں":"ur","گ":"ur","چ":"ur","پ":"ur","ک":"ur","ا":"ur","ب":"ur","ت":"ur","ث":"ur","ج":"ur","ح":"ur","خ":"ur","د":"ur","ر":"ur","ز":"ur","س":"ur","ش":"ur","ص":"ur","ض":"ur","ط":"ur","ظ":"ur","ع":"ur","غ":"ur","ف":"ur","ق":"ur","ل":"ur","م":"ur","ن":"ur","و":"ur","ي":"ur","ی":"ur","ئ":"ur","ء":"ur","ؤ":"ur","إ":"ar","أ":"ar","ة":"ar","ى":"ar","я":"ru","ы":"ru","э":"ru","ё":"ru","ж":"ru","щ":"ru","ф":"ru","ц":"ru","й":"ru","ш":"ru","ю":"ru","д":"ru","г":"ru","п":"ru","л":"ru","о":"ru","р":"ru","а":"ru","в":"ru","к":"ru","м":"ru","с":"ru","т":"ru","н":"ru","е":"ru","и":"ru","у":"ru","б":"ru","з":"ru","х":"ru","ч":"ru","ъ":"ru","ь":"ru","ў":"uk","і":"uk","є":"uk","ґ":"uk","ї":"uk","あ":"ja","い":"ja","う":"ja","え":"ja","お":"ja","か":"ja","き":"ja","く":"ja","け":"ja","こ":"ja","さ":"ja","し":"ja","す":"ja","せ":"ja","そ":"ja","た":"ja","ち":"ja","つ":"ja","て":"ja","と":"ja","な":"ja","に":"ja","ぬ":"ja","ね":"ja","の":"ja","は":"ja","ひ":"ja","ふ":"ja","へ":"ja","ほ":"ja","ア":"ja","イ":"ja","ウ":"ja","エ":"ja","オ":"ja","カ":"ja","キ":"ja","ク":"ja","ケ":"ja","コ":"ja","サ":"ja","シ":"ja","ス":"ja","セ":"ja","ソ":"ja","タ":"ja","チ":"ja","ツ":"ja","テ":"ja","ト":"ja","ニ":"ja","ヌ":"ja","ネ":"ja","ノ":"ja","ハ":"ja","ヒ":"ja","フ":"ja","ヘ":"ja","ホ":"ja","ン":"ja","가":"ko","나":"ko","다":"ko","라":"ko","마":"ko","바":"ko","사":"ko","아":"ko","자":"ko","차":"ko","카":"ko","타":"ko","파":"ko","하":"ko","는":"ko","을":"ko","에":"ko","의":"ko","한":"ko","글":"ko","어":"ko"};
function detectLanguage(text){const counts={};for(const ch of text){const l=langMap[ch];if(l)counts[l]=(counts[l]||0)+1;}const best=Object.entries(counts).sort((a,b)=>b[1]-a[1])[0];if(best&&best[1]>=2)return best[0];if(/[\u4e00-\u9fff]/.test(text))return "zh";if(/[a-zA-Z]/.test(text)){const lower=text.toLowerCase();if(/\b(hola|gracias|porque|quiero|cómo|qué)\b/.test(lower))return "es";if(/\b(bonjour|merci|pourquoi|comment|avec)\b/.test(lower))return "fr";if(/\b(hallo|danke|warum|bitte|und)\b/.test(lower))return "de";if(/\b(olá|obrigado|porque|você|como)\b/.test(lower))return "pt";if(/\b(ciao|grazie|perché|come)\b/.test(lower))return "it";if(/\b(merhaba|teşekkür|nasıl|neden)\b/.test(lower))return "tr";if(/\b(halo|terima kasih|bagaimana|saya)\b/.test(lower))return "id";if(/\b(xin chào|cảm ơn|không|tôi)\b/.test(lower))return "vi";return "en";}return lastLanguage||document.documentElement.lang||"en";}
function addMessage(text,role){const wrap=document.createElement("div");wrap.className="msg "+(role==="user"?"user":"assistant");const body=document.createElement("div");body.textContent=text;wrap.append(body);if(role==="assistant"){const actions=document.createElement("div");actions.className="msg-actions";const speakBtn=document.createElement("button");speakBtn.type="button";speakBtn.textContent="🔊 Read aloud";speakBtn.addEventListener("click",()=>speak(text,lastLanguage));const copy=document.createElement("button");copy.type="button";copy.textContent="Copy";copy.addEventListener("click",()=>navigator.clipboard?.writeText(text).then(()=>notice.textContent="Copied.").catch(()=>notice.textContent="Copy unavailable."));actions.append(speakBtn,copy);wrap.append(actions);}log.append(wrap);wrap.scrollIntoView({block:"end",behavior:"smooth"});return body;}
let activeAudio=null;
async function speak(text,language){
 if(text.length<=3500){
  try{
   voiceStatus.textContent="Preparing a spoken reply in the same language…";
   const result=await invoke({action:"speak",text});
   if(activeAudio){activeAudio.pause();activeAudio=null;}
   activeAudio=new Audio("data:"+result.mimeType+";base64,"+result.audio);
   await activeAudio.play();
   voiceStatus.textContent="Playing spoken reply.";
   activeAudio.onended=()=>{voiceStatus.textContent="Spoken reply finished.";};
   return;
  }catch(error){voiceStatus.textContent="AI voice unavailable; trying a voice installed on this device.";}
 }
 if(!("speechSynthesis"in window)){voiceStatus.textContent="Spoken reply is unavailable on this device; the written answer is available.";return;}
 speechSynthesis.cancel();
 const utterance=new SpeechSynthesisUtterance(text);
 utterance.lang=language||lastLanguage||"en";
 const voices=speechSynthesis.getVoices();
 const match=voices.find(v=>v.lang.toLowerCase().startsWith(utterance.lang.toLowerCase()))||voices.find(v=>v.lang.toLowerCase().startsWith(utterance.lang.split("-")[0].toLowerCase()));
 if(match)utterance.voice=match;
 else voiceStatus.textContent="No installed device voice for "+utterance.lang+". The written answer is available.";
 speechSynthesis.speak(utterance);
}
async function session(){const client=db();if(!client?.auth)throw new Error("Supabase connection not ready. Reload this page.");const {data,error}=await client.auth.getSession();if(error||!data?.session)throw new Error("Please sign in to use Creator AI Studio.");return client;}
async function invoke(body){const client=await session();const {data,error}=await client.functions.invoke("ai-gateway",{body});if(error){if(body.action==="transcribe")throw new Error("आवाज़ समझ नहीं आई। माइक की अनुमति जाँचकर दोबारा बोलें या संदेश लिखें।");if(body.action==="speak")throw new Error("अभी आवाज़ में जवाब उपलब्ध नहीं है। लिखित जवाब उपलब्ध रहेगा।");throw new Error("AI अभी उपलब्ध नहीं है। कृपया थोड़ी देर बाद फिर कोशिश करें।");}if(!data?.ok){if(body.action==="transcribe")throw new Error("आवाज़ को टेक्स्ट में नहीं बदला जा सका। माइक की अनुमति जाँचकर फिर कोशिश करें।");if(body.action==="speak")throw new Error("अभी आवाज़ में जवाब उपलब्ध नहीं है। लिखित जवाब उपलब्ध रहेगा।");if(body.action==="status")throw new Error("AI स्थिति अभी जाँची नहीं जा सकी।");throw new Error("AI अभी उपलब्ध नहीं है। कृपया थोड़ी देर बाद फिर कोशिश करें।");}return data;}
async function sendMessage(){const text=prompt.value.trim();if(!text||busy)return;busy=true;send.disabled=true;voice.disabled=true;lastLanguage=selectedAppLanguage();addMessage(text,"user");prompt.value="";const pending=addMessage("…","assistant");try{const result=await invoke({messages:[...history.slice(-8),{role:"user",content:text}],language:selectedAppLanguage()});pending.textContent=result.answer;history.push({role:"user",content:text},{role:"assistant",content:result.answer});if(history.length>10)history=history.slice(-10);if($("speak-replies").checked)speak(result.answer,lastLanguage);}catch(e){pending.textContent=e.message||"AI unavailable. Please try again.";if(!prompt.value.trim())prompt.value=text;}finally{busy=false;send.disabled=false;voice.disabled=false;prompt.focus();}}
send.addEventListener("click",sendMessage);
prompt.addEventListener("keydown",e=>{if(e.key==="Enter"&&!e.shiftKey){e.preventDefault();sendMessage();}});
document.querySelectorAll("[data-starter]").forEach(btn=>btn.addEventListener("click",()=>{prompt.value=btn.dataset.starter;prompt.focus();}));
const SpeechRecognition=window.SpeechRecognition||window.webkitSpeechRecognition;
let speechRecognizer=null,recording=false;
if(SpeechRecognition){
  speechRecognizer=new SpeechRecognition();
  speechRecognizer.continuous=false;
  speechRecognizer.interimResults=false;
  speechRecognizer.maxAlternatives=1;
  speechRecognizer.onstart=()=>{recording=true;voice.textContent="■";stopVoice.hidden=false;voiceStatus.textContent="आपकी आवाज़ सुनी जा रही है…";};
  speechRecognizer.onresult=event=>{
    const transcript=event.results?.[0]?.[0]?.transcript?.trim()||"";
    if(transcript){prompt.value=[prompt.value.trim(),transcript].filter(Boolean).join(" ");voiceStatus.textContent="आवाज़ टेक्स्ट में बदल गई। जाँचकर Send दबाएँ।";prompt.focus();}
    else voiceStatus.textContent="आवाज़ समझ नहीं आई। फिर कोशिश करें।";
  };
  speechRecognizer.onerror=event=>{recording=false;stopVoice.hidden=true;voice.textContent="🎙️";voiceStatus.textContent=event.error==="not-allowed"?"Microphone permission denied.": "Voice typing पूरी नहीं हुई। फिर कोशिश करें।";};
  speechRecognizer.onend=()=>{recording=false;stopVoice.hidden=true;voice.textContent="🎙️";};
}
function startRecording(){
  if(!speechRecognizer){voiceStatus.textContent="इस browser में voice typing उपलब्ध नहीं है।";return;}
  try{speechRecognizer.lang=selectedAppLanguage();speechRecognizer.start();}
  catch(_){voiceStatus.textContent="Voice service व्यस्त है। थोड़ी देर बाद कोशिश करें।";}
}
voice.addEventListener("click",()=>{if(recording){speechRecognizer?.stop();return;}startRecording();});
stopVoice.addEventListener("click",()=>{if(recording)speechRecognizer?.stop();});
(async()=>{try{await session();const ready=await invoke({action:"status"});const textReady=Boolean(ready.providers?.gemini||ready.providers?.openai||ready.providers?.openrouter);status.textContent="";notice.textContent=textReady?"AI तैयार है। आप लिखकर या माइक से पूछ सकते हैं।":"AI सेवा अभी तैयार नहीं है। कृपया बाद में फिर कोशिश करें।"; }catch(e){status.textContent="";notice.textContent="AI सेवा अभी उपलब्ध नहीं है। कृपया थोड़ी देर बाद फिर कोशिश करें।";}if("speechSynthesis"in window)speechSynthesis.onvoiceschanged=()=>{};})();
window.addEventListener("pagehide",()=>{if(recording)speechRecognizer?.stop();});
})();