use crate::PresetConfig;

/// Menambahkan argumen sws_flags, filter scale sisi pendek, dan tag warna.
pub fn push_video_filters(args: &mut Vec<String>, preset: &PresetConfig) {
    let short_side = preset.height.or(preset.width).unwrap_or(896);

    args.push("-sws_flags".to_string());
    args.push("spline+accurate_rnd".to_string());

    let scale_filter = format!(
        "scale='if(gt(iw,ih),-2,{0})':'if(gt(iw,ih),{0},-2)':flags=spline+accurate_rnd+full_chroma_int+full_chroma_inp",
        short_side
    );

    args.push("-vf".to_string());
    args.push(scale_filter);

    if preset.color_bt709 {
        args.push("-colorspace".to_string());
        args.push("bt709".to_string());
        args.push("-color_primaries".to_string());
        args.push("bt709".to_string());
        args.push("-color_trc".to_string());
        args.push("bt709".to_string());
    }

    match preset.color_range.as_str() {
        "tv" | "limited" => {
            args.push("-color_range".to_string());
            args.push("tv".to_string());
        }
        "pc" | "full" => {
            args.push("-color_range".to_string());
            args.push("pc".to_string());
        }
        _ => {}
    }
}
