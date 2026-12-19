use crate::PresetConfig;

/// Menambahkan argumen encoder H.265 (libx265) dan tag container hvc1.
pub fn push_args(args: &mut Vec<String>, preset: &PresetConfig) {
    let enc_preset = preset
        .encoder_preset
        .as_deref()
        .filter(|s| !s.is_empty())
        .unwrap_or("slow");
    let crf = preset.crf.unwrap_or(25).to_string();

    let range_param = match preset.color_range.as_str() {
        "pc" | "full" => "full",
        _ => "limited",
    };

    let mut x265_params = String::from(
        "ref=5:bframes=5:aq-mode=3:aq-strength=0.8:qg-size=32:\
         psy-rd=1.5:psy-rdoq=1.0:rdoq-level=2:deblock=-1,-1:\
         rc-lookahead=60:me=umh:merange=24:subme=4:\
         wpp=1:frame-threads=0:pools=+:no-sao=1",
    );

    if preset.color_bt709 {
        x265_params.push_str(":colorprim=bt709:transfer=bt709:colormatrix=bt709");
    }
    x265_params.push_str(":range=");
    x265_params.push_str(range_param);

    args.extend(
        [
            "-c:v",
            "libx265",
            "-preset",
            enc_preset,
            "-crf",
            &crf,
            "-profile:v",
            "main",
            "-level:v",
            "4.1",
            "-pix_fmt",
            "yuv420p",
            "-g",
            "120",
            "-keyint_min",
            "30",
            "-x265-params",
            &x265_params,
            "-video_track_timescale",
            "60000",
            "-tag:v",
            "hvc1",
        ]
        .into_iter()
        .map(String::from),
    );
}
