/** Shared audio of the back office: browsers only let a page play sound after a click or a key press. */
let contexto: AudioContext | null = null;

/** Call it from a click or key press: creates/resumes the audio context so later beeps can play. */
export function desbloquearAudio(): void {
  try {
    contexto ??= new AudioContext();
    if (contexto.state === "suspended") void contexto.resume();
  } catch { /* no audio available */ }
}

/** Short two-tone beep (no audio file). Does nothing until the audio was unlocked. */
export function sonar(): void {
  const ctx = contexto;
  if (!ctx || ctx.state !== "running") return;
  try {
    [660, 880].forEach((freq, i) => {
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.frequency.value = freq;
      gain.gain.setValueAtTime(0.18, ctx.currentTime + i * 0.18);
      gain.gain.exponentialRampToValueAtTime(0.0001, ctx.currentTime + i * 0.18 + 0.16);
      osc.connect(gain).connect(ctx.destination);
      osc.start(ctx.currentTime + i * 0.18);
      osc.stop(ctx.currentTime + i * 0.18 + 0.17);
    });
  } catch { /* no audio available */ }
}
