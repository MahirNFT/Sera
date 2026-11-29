package et.sera.nativeapp

/** Preserve the cover format. New square avatars use the same 512px ceiling as web.
 * Do not upscale smaller crops; existing original URLs and storage policies are unchanged.
 */
internal fun seraProfilePhotoWidth(cropWidth:Int,cover:Boolean):Int{
    require(cropWidth>0)
    return minOf(cropWidth,if(cover)1200 else 512)
}
