import { NextRequest, NextResponse } from "next/server";
import { currentUser, serverClient } from "@/lib/supabase/server";

export const dynamic = "force-dynamic";
const responseHeaders = { "Cache-Control": "private, no-store" };
const errorResponse = (error: string, status: number) =>
  NextResponse.json({ error }, { status, headers: responseHeaders });

const uuidPattern = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

export async function GET(request: NextRequest) {
  const user = await currentUser();
  if (!user?.email_confirmed_at) return errorResponse("Sign in to view your upload.", 401);
  const id = request.nextUrl.searchParams.get("id");
  if (!id || !uuidPattern.test(id)) return errorResponse("Invalid video identifier.", 400);

  const db = await serverClient();
  const { data, error } = await db.from("sera_videos")
    .select("id,status,byte_size,processed_byte_size")
    .eq("id", id).eq("author_id", user.id)
    .maybeSingle();
  if (error) return errorResponse("Video status is currently unavailable.", 503);
  if (!data) return errorResponse("Video not found.", 404);

  // Deliberately omit storage paths and internal processing error details.
  return NextResponse.json({
    id: data.id,
    status: data.status,
    originalBytes: Number(data.byte_size) || null,
    processedBytes: Number(data.processed_byte_size) || null
  }, { headers: responseHeaders });
}
