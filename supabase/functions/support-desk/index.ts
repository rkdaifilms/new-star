import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

function cors(req: Request) {
  const origin = req.headers.get("Origin") || "";
  const allowed = new Set([
    "https://new-star-delta.vercel.app",
    "https://new-star-nepal.netlify.app",
    "https://new-star-rkdaifilms-8858.vercel.app"
  ]);
  const originAllowed = !origin || allowed.has(origin) ||
    (() => { try { const u = new URL(origin); return u.protocol === "https:" && u.hostname.startsWith("new-star-") && u.hostname.endsWith(".vercel.app") && u.hostname.includes("rkdaifilms-8858"); } catch { return false; } })();
  return {
    "Access-Control-Allow-Origin": origin && originAllowed ? origin : "https://new-star-delta.vercel.app",
    "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
    "Access-Control-Allow-Methods": "POST, OPTIONS",
    "Content-Type": "application/json",
    "Vary": "Origin"
  };
}
function response(data: unknown, status: number, headers: Record<string,string>) {
  return new Response(JSON.stringify(data), { status, headers });
}
const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
const categories = new Set(["account","login","upload","playback","profile","live","payments","privacy","bug","safety","other"]);
const statuses = new Set(["open","in_progress","waiting_for_user","resolved","closed"]);
const priorities = new Set(["low","normal","high","urgent"]);

Deno.serve(async (req: Request) => {
  const headers = cors(req);
  if (req.method === "OPTIONS") return new Response("ok", {headers});
  if (req.method !== "POST") return response({ok:false,error:"Method not allowed"},405,headers);
  const origin = req.headers.get("Origin") || "";
  if (origin && headers["Access-Control-Allow-Origin"] !== origin) return response({ok:false,error:"Origin not allowed"},403,headers);
  const url = Deno.env.get("SUPABASE_URL"), anon = Deno.env.get("SUPABASE_ANON_KEY"), service = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!url || !anon || !service) return response({ok:false,error:"Support service is not configured"},503,headers);
  const authorization = req.headers.get("Authorization") || "";
  if (!authorization.startsWith("Bearer ")) return response({ok:false,error:"Sign in to contact support"},401,headers);
  const userClient = createClient(url,anon,{global:{headers:{Authorization:authorization}},auth:{persistSession:false,autoRefreshToken:false}});
  const {data:{user},error:userError}=await userClient.auth.getUser();
  if (userError || !user) return response({ok:false,error:"Your session is invalid. Sign in again."},401,headers);
  let body:any;
  try { body=await req.json(); } catch { return response({ok:false,error:"Invalid request"},400,headers); }
  const admin=createClient(url,service,{auth:{persistSession:false,autoRefreshToken:false}});
  const action=String(body.action||"");

  if (action==="create_content_report") {
    const targetType=String(body.target_type||""), targetId=String(body.target_id||"").trim();
    const reason=String(body.reason||""), details=typeof body.details==="string"?body.details.trim():null;
    const allowedTargets=new Set(["video","comment","user"]);
    const allowedReasons=new Set(["copyright","harassment","spam","scam","nudity_or_sexual_content","violence","dangerous_content","child_safety","privacy","other"]);
    if (!allowedTargets.has(targetType) || !targetId || targetId.length>240 || !allowedReasons.has(reason) || (details!==null && details.length>1200)) {
      return response({ok:false,error:"Report details are invalid. Check the target, reason, and description length."},400,headers);
    }
    const {count,error:countError}=await admin.from("content_reports").select("id",{count:"exact",head:true})
      .eq("reporter_id",user.id).gte("created_at",new Date(Date.now()-24*60*60*1000).toISOString());
    if (countError) return response({ok:false,error:"Could not verify the report limit"},503,headers);
    if ((count||0)>=20) return response({ok:false,error:"You have reached the daily report limit. Please try again later."},429,headers);
    const {data:report,error}=await admin.from("content_reports").insert({
      reporter_id:user.id,target_type:targetType,target_id:targetId,reason,details
    }).select("id,target_type,target_id,reason,status,created_at").single();
    if (error || !report) return response({ok:false,error:"Your report could not be saved. Please retry."},500,headers);
    const ownerRows=await admin.schema("private").from("admin_users").select("user_id").eq("role","owner");
    const notices=[{user_id:user.id,actor_id:user.id,type:"content_report_received",message:"आपकी report दर्ज हो गई है। टीम इसकी निष्पक्ष समीक्षा करेगी। Report ID: "+report.id,is_read:false}];
    for (const owner of ownerRows.data||[]) notices.push({user_id:owner.user_id,actor_id:user.id,type:"content_report_new",message:"New "+targetType+" report: "+reason,is_read:false});
    const {error:noticeError}=await admin.from("notifications").insert(notices);
    if (noticeError) console.error("Content report notification insert failed:",noticeError.message);
    return response({ok:true,report,notification_created:!noticeError},201,headers);
  }

  if (action==="create_ticket") {
    const category=String(body.category||"other"), subject=String(body.subject||"").trim(), description=String(body.description||"").trim();
    if (!categories.has(category) || subject.length<4 || subject.length>140 || description.length<10 || description.length>4000) {
      return response({ok:false,error:"Choose a valid issue type. Subject must be 4–140 characters and details 10–4,000 characters."},400,headers);
    }
    const {count,error:countError}=await admin.from("support_tickets").select("id",{count:"exact",head:true})
      .eq("user_id",user.id).gte("created_at",new Date(Date.now()-24*60*60*1000).toISOString());
    if (countError) return response({ok:false,error:"Could not verify the support request limit"},503,headers);
    if ((count||0)>=5) return response({ok:false,error:"You have reached the daily support request limit. Please check your existing tickets or try tomorrow."},429,headers);
    const {data:ticket,error}=await admin.from("support_tickets").insert({user_id:user.id,category,subject,description})
      .select("id,category,subject,status,priority,created_at,updated_at").single();
    if (error || !ticket) return response({ok:false,error:"Your support request could not be saved. Please retry."},500,headers);
    const ownerRows=await admin.schema("private").from("admin_users").select("user_id").eq("role","owner");
    const notices=[{user_id:user.id,actor_id:user.id,type:"support_ticket_received",message:"आपकी support request दर्ज हो गई है। Ticket ID: "+ticket.id+". टीम इसकी समीक्षा करेगी।",is_read:false}];
    for (const owner of ownerRows.data||[]) notices.push({user_id:owner.user_id,actor_id:user.id,type:"support_ticket_new",message:"New support ticket: "+category+" — "+subject,is_read:false});
    const {error:noticeError}=await admin.from("notifications").insert(notices);
    if (noticeError) console.error("Support ticket notification insert failed:",noticeError.message);
    return response({ok:true,ticket,notification_created:!noticeError},201,headers);
  }

  if (action==="issue_user_warning") {
    const {data:role,error:roleError}=await admin.schema("private").from("admin_users").select("role").eq("user_id",user.id).maybeSingle();
    if (roleError || role?.role!=="owner") return response({ok:false,error:"Verified Developer Owner access required"},403,headers);
    const targetUserId=String(body.target_user_id||""), reportId=String(body.report_id||"");
    const message=String(body.message||"").trim();
    if (!uuid.test(targetUserId) || !uuid.test(reportId) || targetUserId===user.id || message.length<10 || message.length>1200) {
      return response({ok:false,error:"Warning request is invalid"},400,headers);
    }
    const {data:report,error:reportError}=await admin.from("content_reports").select("id,target_type,target_id,status")
      .eq("id",reportId).maybeSingle();
    if (reportError) return response({ok:false,error:"Could not verify the report"},503,headers);
    if (!report || report.target_type!=="user" || report.target_id!==targetUserId || report.status!=="actioned") {
      return response({ok:false,error:"A warning requires an actioned user report matching this account"},409,headers);
    }
    const {error:noticeError}=await admin.from("notifications").insert({
      user_id:targetUserId,actor_id:user.id,type:"moderation_warning",
      message:"New Star Community Safety notice: "+message,is_read:false
    });
    if (noticeError) return response({ok:false,error:"Warning notification could not be delivered"},500,headers);
    const {error:auditError}=await admin.schema("private").from("admin_audit_logs").insert({
      actor_id:user.id,action:"moderation_warning_sent",target_type:"user",target_id:targetUserId,
      details:{report_id:reportId,notification_type:"moderation_warning"}
    });
    return response({ok:true,notification_sent:true,audit_logged:!auditError},200,headers);
  }

  if (action==="list_my_tickets") {
    const {data,error}=await admin.from("support_tickets").select("id,category,subject,description,status,priority,resolution,created_at,updated_at,resolved_at")
      .eq("user_id",user.id).order("created_at",{ascending:false}).limit(50);
    if (error) return response({ok:false,error:"Could not load your support requests"},500,headers);
    return response({ok:true,tickets:data||[]},200,headers);
  }

  if (action==="list_owner_tickets" || action==="review_ticket") {
    const {data:role,error:roleError}=await admin.schema("private").from("admin_users").select("role").eq("user_id",user.id).maybeSingle();
    if (roleError || role?.role!=="owner") return response({ok:false,error:"Verified Developer Owner access required"},403,headers);
    if (action==="list_owner_tickets") {
      const {data,error}=await admin.from("support_tickets").select("id,user_id,category,subject,description,status,priority,resolution,assigned_to,created_at,updated_at")
        .order("created_at",{ascending:false}).limit(100);
      if (error) return response({ok:false,error:"Could not load support queue"},500,headers);
      return response({ok:true,tickets:data||[]},200,headers);
    }
    const id=String(body.ticket_id||""), status=String(body.status||""), resolution=String(body.resolution||"").trim();
    if (!uuid.test(id) || !statuses.has(status) || resolution.length>2000 || (status==="resolved" && resolution.length<3)) {
      return response({ok:false,error:"Invalid ticket update. A resolution note is required when resolving."},400,headers);
    }
    const update:any={status,resolution:resolution||null,assigned_to:user.id,updated_at:new Date().toISOString(),resolved_at:status==="resolved"?new Date().toISOString():null};
    const {data:ticket,error}=await admin.from("support_tickets").update(update).eq("id",id)
      .select("id,user_id,category,subject,status,priority,resolution,updated_at,resolved_at").maybeSingle();
    if (error) return response({ok:false,error:"Could not update support ticket"},500,headers);
    if (!ticket) return response({ok:false,error:"Support ticket not found"},404,headers);
    const message=status==="resolved"?"आपकी support request हल कर दी गई है। "+resolution:"आपकी support request की स्थिति अपडेट हुई है: "+status+(resolution?" — "+resolution:"");
    const {error:noticeError}=await admin.from("notifications").insert({user_id:ticket.user_id,actor_id:user.id,type:"support_ticket_update",message,is_read:false});
    await admin.schema("private").from("admin_audit_logs").insert({actor_id:user.id,action:"support_ticket_reviewed",target_type:"support_ticket",target_id:id,details:{status,resolution:resolution||null}});
    return response({ok:true,ticket,notification_created:!noticeError},200,headers);
  }
  return response({ok:false,error:"Unknown support action"},400,headers);
});
