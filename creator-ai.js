(()=>{"use strict";
const $=id=>document.getElementById(id);
const db=()=>window.supabaseClient||window.cloudClient;
const SUPPORTED_LANGUAGES={hi:"Hindi",ne:"Nepali",en:"English",zh:"Chinese (Simplified)",es:"Spanish",fr:"French",ar:"Arabic",ja:"Japanese",de:"German",ru:"Russian",pt:"Portuguese",it:"Italian",ko:"Korean",tr:"Turkish",bn:"Bengali",ur:"Urdu",id:"Indonesian",vi:"Vietnamese",th:"Thai",fa:"Persian",sw:"Swahili",nl:"Dutch",pl:"Polish",uk:"Ukrainian",el:"Greek"};
function selectedAppLanguage(){try{const p=JSON.parse(localStorage.getItem("newstar_preferences")||"{}");return Object.prototype.hasOwnProperty.call(SUPPORTED_LANGUAGES,p.language)?p.language:"hi";}catch(_){return "hi";}}
const uiText=(key,fallback)=>window.NewStarTranslations?.[selectedAppLanguage()]?.[key]||fallback;

const log=$("chat-log"),prompt=$("prompt"),send=$("send"),voice=$("voice"),stopVoice=$("stop-voice"),status=$("gateway-status"),voiceStatus=$("voice-status"),notice=$("notice"),imageResult=$("image-result");
let history=[],busy=false,recorder=null,stream=null,chunks=[],recording=false,pendingSendAfterTranscription=false,lastLanguage="en",imageMode=false,speechRecognizer=null,speechMode=false;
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
async function invoke(body){const client=await session();const {data,error}=await client.functions.invoke("ai-gateway",{body});if(error){if(body.action==="image")throw new Error("अभी तस्वीर नहीं बन पाई। थोड़ी देर बाद फिर कोशिश करें।");if(body.action==="transcribe")throw new Error("आवाज़ समझ नहीं आई। माइक की अनुमति जाँचकर दोबारा बोलें या संदेश लिखें।");if(body.action==="speak")throw new Error("अभी आवाज़ में जवाब उपलब्ध नहीं है। लिखित जवाब उपलब्ध रहेगा।");throw new Error("AI अभी उपलब्ध नहीं है। कृपया थोड़ी देर बाद फिर कोशिश करें।");}if(!data?.ok){if(body.action==="image")throw new Error("तस्वीर बनाने की सेवा अभी उपलब्ध नहीं है। कृपया थोड़ी देर बाद फिर कोशिश करें।");if(body.action==="transcribe")throw new Error("आवाज़ को टेक्स्ट में नहीं बदला जा सका। माइक की अनुमति जाँचकर फिर कोशिश करें।");if(body.action==="speak")throw new Error("अभी आवाज़ में जवाब उपलब्ध नहीं है। लिखित जवाब उपलब्ध रहेगा।");if(body.action==="status")throw new Error("AI स्थिति अभी जाँची नहीं जा सकी।");throw new Error("AI अभी उपलब्ध नहीं है। कृपया थोड़ी देर बाद फिर कोशिश करें।");}return data;}
function isImageRequest(text){return /\\b(generate|create|make|draw|paint|render)\\s+(?:me\\s+)?(?:an?\\s+)?(?:image|picture|photo|illustration|thumbnail)\\b/i.test(text)||/(?:तस्वीर|फोटो|चित्र|इमेज|छवि).*(?:बना|तैयार|जनरेट|दिखा)|(?:बना|तैयार|जनरेट).*(?:तस्वीर|फोटो|चित्र|इमेज|छवि)/u.test(text);}
async function sendMessage(){const text=prompt.value.trim();if(!text||busy)return;if(imageMode||isImageRequest(text)){await generateImage(text);return;}busy=true;send.disabled=true;voice.disabled=true;lastLanguage=detectLanguage(text);addMessage(text,"user");prompt.value="";const pending=addMessage("…","assistant");try{const result=await invoke({messages:[...history.slice(-8),{role:"user",content:text}],language:selectedAppLanguage()});pending.textContent=result.answer;history.push({role:"user",content:text},{role:"assistant",content:result.answer});if(history.length>10)history=history.slice(-10);if($("speak-replies").checked)speak(result.answer,lastLanguage);}catch(e){pending.textContent=e.message||"AI unavailable. Please try again.";if(!prompt.value.trim())prompt.value=text;}finally{busy=false;send.disabled=false;voice.disabled=false;prompt.focus();}}
async function generateImage(overrideDescription){const description=(typeof overrideDescription==="string"?overrideDescription:prompt.value).trim();if(busy)return;if(!description){notice.textContent="पहले तस्वीर का विवरण लिखें, फिर Generate image दबाएँ।";prompt.focus();return;}busy=true;send.disabled=true;voice.disabled=true;lastLanguage=detectLanguage(description);addMessage("🎨 "+description,"user");prompt.value="";imageResult.hidden=false;imageResult.replaceChildren();const label=document.createElement("p");label.textContent="Creating your image…";imageResult.append(label);try{const result=await invoke({action:"image",prompt:description,language:selectedAppLanguage()});if(typeof result.image!=="string"||result.image.length<100)throw new Error("Image provider returned no usable image data.");const mime=/^image\\/(png|jpeg|webp)$/i.test(result.mimeType||"")?result.mimeType:"image/png";const img=document.createElement("img");img.alt="AI generated creator image";img.src="data:"+mime+";base64,"+result.image;img.onerror=()=>{label.textContent="Image returned, but this device could not display it. Please retry.";};const save=document.createElement("a");save.href=img.src;save.download="new-star-creator-image."+({"image/jpeg":"jpg","image/webp":"webp"}[mime]||"png");save.textContent="Save image";save.style.color="#ff9bb0";imageResult.replaceChildren(img,save);}catch(e){label.textContent=e.message||"Image generation failed.";}finally{busy=false;send.disabled=false;voice.disabled=false;}}
send.addEventListener("click",()=>{
 if(recording){
  pendingSendAfterTranscription=true;
  send.disabled=true;
  voiceStatus.textContent="रिकॉर्डिंग रोककर आवाज़ को टेक्स्ट में बदल रहे हैं…";
  if(speechMode&&speechRecognizer){try{speechRecognizer.stop();}catch(_){finishSpeechRecognition();}}
  else if(recorder&&recorder.state!=="inactive")recorder.stop();
  return;
 }
 imageMode?generateImage():sendMessage();
});
prompt.addEventListener("keydown",e=>{if(e.key==="Enter"&&!e.shiftKey){e.preventDefault();imageMode?generateImage():sendMessage();}});
$("image-mode").addEventListener("click",()=>{imageMode=!imageMode;$("image-mode").classList.toggle("active",imageMode);send.textContent=imageMode?uiText("ai.generateImage","Generate image"):uiText("ai.send","Send");prompt.placeholder=imageMode?uiText("ai.imagePlaceholder","Describe the image you want to create…"):uiText("ai.askPlaceholder","Ask anything or describe your video idea…");notice.textContent=imageMode?uiText("ai.imageNotice","Image generation uses the configured image provider."):uiText("ai.signinNotice","Sign in required. Do not enter passwords, OTPs, API keys or private financial details.");});
document.querySelectorAll("[data-starter]").forEach(btn=>btn.addEventListener("click",()=>{imageMode=false;$("image-mode").classList.remove("active");send.textContent="Send";prompt.value=btn.dataset.starter;prompt.focus();}));
function finishSpeechRecognition(){
 recording=false;speechMode=false;stopVoice.hidden=true;voice.disabled=false;
 voice.textContent="🎙️";voice.setAttribute("aria-label","माइक से बोलें");
 if(pendingSendAfterTranscription){pendingSendAfterTranscription=false;if(prompt.value.trim())sendMessage();else send.disabled=false;}
}
function startSpeechRecognition(){
 const SpeechApi=window.SpeechRecognition||window.webkitSpeechRecognition;
 if(!SpeechApi)return false;
 try{
  const recognition=new SpeechApi();
  speechRecognizer=recognition;speechMode=true;recording=true;
  const langTags={hi:"hi-IN",ne:"ne-NP",en:"en-US",bn:"bn-IN",ur:"ur-PK",ar:"ar-SA",zh:"zh-CN",es:"es-ES",fr:"fr-FR",ja:"ja-JP",de:"de-DE",ru:"ru-RU",pt:"pt-PT",it:"it-IT",ko:"ko-KR",tr:"tr-TR",id:"id-ID",vi:"vi-VN",th:"th-TH",fa:"fa-IR",sw:"sw-KE",nl:"nl-NL",pl:"pl-PL",uk:"uk-UA",el:"el-GR"};
  recognition.lang=langTags[selectedAppLanguage()]||"en-US";
  recognition.continuous=true;recognition.interimResults=true;recognition.maxAlternatives=1;
  const base=prompt.value.trim();let finalText="";
  recognition.onstart=()=>{voice.textContent="■";voice.setAttribute("aria-label","रिकॉर्डिंग रोकें");stopVoice.hidden=false;voiceStatus.textContent="🎙️ सुन रहा है… बोलते रहें। आपकी आवाज़ का टेक्स्ट नीचे दिखाई देगा।";};
  recognition.onresult=event=>{
   let interim="";finalText="";
   for(let i=0;i<event.results.length;i++){
    const part=event.results[i][0]?.transcript||"";
    if(event.results[i].isFinal)finalText+=part+" ";else interim+=part;
   }
   const combined=[base,finalText.trim(),interim.trim()].filter(Boolean).join(" ").trim();
   prompt.value=combined.slice(0,8000);
   voiceStatus.textContent=interim?"सुन रहा है: "+interim:"आवाज़ टेक्स्ट में बदल गई। बोलना जारी रख सकते हैं।";
  };
  recognition.onerror=event=>{
   const errors={"not-allowed":"Microphone permission नहीं मिली। Browser settings में Microphone allow करें।","service-not-allowed":"इस device पर speech recognition service बंद है।","no-speech":"आवाज़ नहीं मिली। दोबारा बोलकर देखें।","audio-capture":"Microphone उपलब्ध नहीं है।","network":"Speech service के लिए Internet जाँचें।","aborted":"Voice typing रोक दी गई।"};
   voiceStatus.textContent=errors[event.error]||("Voice typing error: "+event.error);
  };
  recognition.onend=()=>{speechRecognizer=null;finishSpeechRecognition();};
  recognition.start();
  return true;
 }catch(error){
  speechRecognizer=null;speechMode=false;recording=false;
  voiceStatus.textContent=error.message||"Live voice typing शुरू नहीं हुई। Audio recording fallback आज़माएँ।";
  return false;
 }
}
async function startRecording(){
 // Prefer server-side multilingual transcription; it can detect the spoken language instead of forcing the app UI language.
 if(!navigator.mediaDevices?.getUserMedia||!window.MediaRecorder){
  voiceStatus.textContent="इस browser में live speech typing और audio recording उपलब्ध नहीं हैं। Microphone permission जाँचें या लिखकर भेजें।";return;
 }
 try{
  stream=await navigator.mediaDevices.getUserMedia({audio:{echoCancellation:true,noiseSuppression:true,autoGainControl:true}});
  const options=["audio/webm;codecs=opus","audio/webm","audio/mp4","audio/ogg"].map(mimeType=>({mimeType}));
  const supported=options.find(o=>MediaRecorder.isTypeSupported(o.mimeType));
  recorder=new MediaRecorder(stream,supported||{});
  chunks=[];recorder.ondataavailable=e=>{if(e.data?.size)chunks.push(e.data);};
  recorder.onstop=async()=>{
   recording=false;stopVoice.hidden=true;voice.disabled=false;voice.textContent="🎙️";voice.setAttribute("aria-label","माइक से बोलें");
   stream?.getTracks().forEach(t=>t.stop());stream=null;
   const blob=new Blob(chunks,{type:recorder.mimeType||"audio/webm"});
   if(blob.size<100){voiceStatus.textContent="आवाज़ रिकॉर्ड नहीं हुई। Microphone permission और device mic जाँचें।";if(pendingSendAfterTranscription){pendingSendAfterTranscription=false;send.disabled=false;}return;}
   if(blob.size>7*1024*1024){voiceStatus.textContent="Recording बहुत बड़ी है। छोटा voice message रिकॉर्ड करें।";if(pendingSendAfterTranscription){pendingSendAfterTranscription=false;send.disabled=false;}return;}
   voiceStatus.textContent="Gemini AI आवाज़ को टेक्स्ट में बदल रहा है…";
   try{
    const base64=await new Promise((resolve,reject)=>{const reader=new FileReader();reader.onload=()=>resolve(String(reader.result).split(",")[1]);reader.onerror=reject;reader.readAsDataURL(blob);});
    const result=await invoke({action:"transcribe",audio:base64,mimeType:blob.type.split(";")[0]||"audio/webm"});
    lastLanguage=result.language||lastLanguage;prompt.value=(result.transcript||"").trim();
    voiceStatus.textContent=prompt.value?"आवाज़ टेक्स्ट में बदल गई। जाँचकर Send दबाएँ।":"कोई टेक्स्ट नहीं मिला। फिर बोलकर कोशिश करें।";
    prompt.focus();
    if(pendingSendAfterTranscription){pendingSendAfterTranscription=false;if(prompt.value.trim())await sendMessage();else send.disabled=false;}
   }catch(error){
    voiceStatus.textContent=error.message||"Voice transcription पूरी नहीं हुई। लिखकर भेज सकते हैं।";
    if(pendingSendAfterTranscription){pendingSendAfterTranscription=false;send.disabled=false;}
   }
  };
  recorder.start(250);recording=true;voice.textContent="■";voice.setAttribute("aria-label","रिकॉर्डिंग रोकें");stopVoice.hidden=false;
  voiceStatus.textContent="आपकी आवाज़ रिकॉर्ड हो रही है… रोकने पर Gemini AI उसे टेक्स्ट में बदलेगा।";
 }catch(error){
  recording=false;stream?.getTracks().forEach(t=>t.stop());stream=null;
  voiceStatus.textContent=error.name==="NotAllowedError"?"Microphone permission denied. Browser settings में microphone allow करें.":(error.message||"Microphone शुरू नहीं हुआ।");
 }
}
voice.addEventListener("click",()=>{
 if(recording){
  if(speechMode&&speechRecognizer){try{speechRecognizer.stop();}catch(_){finishSpeechRecognition();}}
  else if(recorder&&recorder.state!=="inactive")recorder.stop();
  return;
 }
 startRecording();
});
stopVoice.addEventListener("click",()=>{
 if(!recording)return;
 if(speechMode&&speechRecognizer){try{speechRecognizer.stop();}catch(_){finishSpeechRecognition();}}
 else if(recorder&&recorder.state!=="inactive")recorder.stop();
});
window.addEventListener("pagehide",()=>{if(recording&&recorder?.state!=="inactive")recorder.stop();stream?.getTracks().forEach(t=>t.stop());});
})();