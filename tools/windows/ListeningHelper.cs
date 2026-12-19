// ============================================================================
// SpellLearn Listening Helper  (spelllearn-listening-helper.exe)
//
// Windows helper for the SpellLearn "Listening" feature: while the user is
// doing a Listening exercise, mute Discord's render audio sessions and the
// microphone (all active capture endpoints), then restore exactly what was
// changed.  No Discord settings, hotkeys, volume levels or keyboard hooks are
// touched - only Windows Core Audio (WASAPI) mute states.
//
// CLI:
//   spelllearn-listening-helper.exe watch --state <file> [--poll-ms N]
//                                         [--processes Discord,DiscordPTB,...]
//   spelllearn-listening-helper.exe recover --state <file>
//
// watch:
//   * restores any stale state left in --state by a previous crashed run,
//     then starts a fresh state file;
//   * mutes every target-process render session on every active render
//     endpoint (ISimpleAudioVolume.SetMute(true)); sessions that were already
//     muted are left untouched and are NOT recorded;
//   * once at least one target-process audio session exists, mutes every
//     active capture endpoint (IAudioEndpointVolume.SetMute(true)); capture
//     endpoints that were already muted are left untouched and not recorded;
//   * keeps polling: new target sessions are muted and recorded, vanished
//     target render sessions are dropped from the record, newly appeared
//     capture endpoints are muted while the microphone is engaged;
//   * until stdin delivers a line "release" or stdin reaches EOF (parent
//     process / game died), then restores recorded render sessions and
//     capture endpoints (SetMute(false)), deletes the state file and exits 0.
//
// recover:
//   * if the state file exists, restores the recorded mute=false states and
//     deletes the file; if it does not exist, does nothing; exit 0.
//
// State file (UTF-8 text, atomic write: temp file + fsync + replace/rename):
//   SPELLLEARN-LISTENING-STATE v1
//   render <base64(UTF-8 session instance identifier)>
//   capture <base64(UTF-8 capture endpoint id)>
//
// Exit codes:
//   0  done (restore complete / nothing to recover)
//   1  restore incomplete (unresolved records are kept in the state file for
//      a later `recover`), state file could not be written/deleted, or a
//      fatal error occurred
//   2  usage / argument error
//
// stdout protocol: one ASCII line per event, first token is one of
//   READY, MUTED, RESTORED, ERROR, INFO.
// stdout write failures (closed pipe) are swallowed so that the helper still
// restores audio state before exiting.
//
// Build: see build-listening-helper.ps1
//   csc.exe /nologo /target:exe /platform:x64 /optimize+ /warn:4
//           /r:System.dll /r:System.Core.dll /out:<exe> ListeningHelper.cs
// No third-party dependencies; .NET Framework 4.x only (C# 5 syntax).
// ============================================================================

using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Globalization;
using System.IO;
using System.Runtime.InteropServices;
using System.Text;
using System.Threading;

namespace SpellLearn.ListeningHelper
{
  // ==========================================================================
  // Core Audio (WASAPI) COM interop
  // ==========================================================================

  internal enum EDataFlow
  {
    eRender = 0,
    eCapture = 1,
    eAll = 2
  }

  internal enum ERole
  {
    eConsole = 0,
    eMultimedia = 1,
    eCommunications = 2
  }

  [ComImport, Guid("BCDE0395-E52F-467C-8E3D-C4579291692E")]
  internal class MMDeviceEnumeratorComObject
  {
  }

  [ComImport, Guid("A95664D2-9614-4F35-A746-DE8DB63617E6"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
  internal interface IMMDeviceEnumerator
  {
    [PreserveSig] int EnumAudioEndpoints(EDataFlow dataFlow, int dwStateMask, out IMMDeviceCollection ppDevices);
    [PreserveSig] int GetDefaultAudioEndpoint(EDataFlow dataFlow, ERole role, out IMMDevice ppEndpoint);
    [PreserveSig] int GetDevice([MarshalAs(UnmanagedType.LPWStr)] string pwstrId, out IMMDevice ppDevice);
    [PreserveSig] int RegisterEndpointNotificationCallback(IntPtr pClient);
    [PreserveSig] int UnregisterEndpointNotificationCallback(IntPtr pClient);
  }

  [ComImport, Guid("0BD7A1BE-7A1A-44DB-8397-CC5392387B5E"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
  internal interface IMMDeviceCollection
  {
    [PreserveSig] int GetCount(out int pcDevices);
    [PreserveSig] int Item(int nDevice, out IMMDevice ppDevice);
  }

  [ComImport, Guid("D666063F-1587-4E43-81F1-B948E807363F"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
  internal interface IMMDevice
  {
    [PreserveSig] int Activate(ref Guid iid, uint dwClsCtx, IntPtr pActivationParams, [MarshalAs(UnmanagedType.IUnknown)] out object ppInterface);
    [PreserveSig] int OpenPropertyStore(int stgmAccess, out IntPtr ppProperties);
    [PreserveSig] int GetId([MarshalAs(UnmanagedType.LPWStr)] out string ppstrId);
    [PreserveSig] int GetState(out int pdwState);
  }

  // IAudioSessionManager2 : IAudioSessionManager (vtable: 2 base + 8 own methods)
  [ComImport, Guid("77AA99A0-1BD6-484F-8BC7-2C654C9A9B6F"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
  internal interface IAudioSessionManager2
  {
    [PreserveSig] int GetAudioSessionControl(IntPtr audioSessionGuid, uint streamFlags, out IntPtr sessionControl);
    [PreserveSig] int GetSimpleAudioVolume(IntPtr audioSessionGuid, uint streamFlags, out ISimpleAudioVolume audioVolume);
    [PreserveSig] int GetSessionEnumerator(out IAudioSessionEnumerator sessionEnum);
    [PreserveSig] int GetSessionControl([MarshalAs(UnmanagedType.LPWStr)] string sessionId, out IntPtr sessionControl);
    [PreserveSig] int RegisterSessionNotification(IntPtr sessionNotification);
    [PreserveSig] int UnregisterSessionNotification(IntPtr sessionNotification);
    [PreserveSig] int RegisterDuckNotification([MarshalAs(UnmanagedType.LPWStr)] string sessionId, IntPtr duckNotification);
    [PreserveSig] int UnregisterDuckNotification(IntPtr duckNotification);
  }

  [ComImport, Guid("E2F5BB11-0570-40CA-ACDD-3AA01277DEE8"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
  internal interface IAudioSessionEnumerator
  {
    [PreserveSig] int GetCount(out int sessionCount);
    [PreserveSig] int GetSession(int sessionIndex, out IAudioSessionControl session);
  }

  // IAudioSessionControl (vtable: 9 methods)
  [ComImport, Guid("F4B1A599-7266-4319-A8CA-E70ACB11E8CD"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
  internal interface IAudioSessionControl
  {
    [PreserveSig] int GetState(out int pRetVal);
    [PreserveSig] int GetDisplayName([MarshalAs(UnmanagedType.LPWStr)] out string pRetVal);
    [PreserveSig] int SetDisplayName([MarshalAs(UnmanagedType.LPWStr)] string value, ref Guid eventContext);
    [PreserveSig] int GetIconPath([MarshalAs(UnmanagedType.LPWStr)] out string pRetVal);
    [PreserveSig] int SetIconPath([MarshalAs(UnmanagedType.LPWStr)] string value, ref Guid eventContext);
    [PreserveSig] int GetGroupingParam(out Guid pRetVal);
    [PreserveSig] int SetGroupingParam(ref Guid overrideId, ref Guid eventContext);
    [PreserveSig] int RegisterAudioSessionNotification(IntPtr newNotifications);
    [PreserveSig] int UnregisterAudioSessionNotification(IntPtr newNotifications);
  }

  // IAudioSessionControl2 : IAudioSessionControl (vtable: 9 base + 5 own methods)
  [ComImport, Guid("BFB7FF88-7239-4FC9-8FA2-07C950BE9C6D"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
  internal interface IAudioSessionControl2
  {
    [PreserveSig] int GetState(out int pRetVal);
    [PreserveSig] int GetDisplayName([MarshalAs(UnmanagedType.LPWStr)] out string pRetVal);
    [PreserveSig] int SetDisplayName([MarshalAs(UnmanagedType.LPWStr)] string value, ref Guid eventContext);
    [PreserveSig] int GetIconPath([MarshalAs(UnmanagedType.LPWStr)] out string pRetVal);
    [PreserveSig] int SetIconPath([MarshalAs(UnmanagedType.LPWStr)] string value, ref Guid eventContext);
    [PreserveSig] int GetGroupingParam(out Guid pRetVal);
    [PreserveSig] int SetGroupingParam(ref Guid overrideId, ref Guid eventContext);
    [PreserveSig] int RegisterAudioSessionNotification(IntPtr newNotifications);
    [PreserveSig] int UnregisterAudioSessionNotification(IntPtr newNotifications);
    [PreserveSig] int GetSessionIdentifier([MarshalAs(UnmanagedType.LPWStr)] out string pRetVal);
    [PreserveSig] int GetSessionInstanceIdentifier([MarshalAs(UnmanagedType.LPWStr)] out string pRetVal);
    [PreserveSig] int GetProcessId(out uint pRetVal);
    [PreserveSig] int IsSystemSoundsSession();
    [PreserveSig] int SetDuckingPreference([MarshalAs(UnmanagedType.Bool)] bool optOut);
  }

  // ISimpleAudioVolume (vtable: 4 methods)
  [ComImport, Guid("87CE5498-68D6-44E5-9215-6DA47EF883D8"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
  internal interface ISimpleAudioVolume
  {
    [PreserveSig] int SetMasterVolume(float fLevel, ref Guid eventContext);
    [PreserveSig] int GetMasterVolume(out float pfLevel);
    [PreserveSig] int SetMute([MarshalAs(UnmanagedType.Bool)] bool bMute, ref Guid eventContext);
    [PreserveSig] int GetMute([MarshalAs(UnmanagedType.Bool)] out bool pbMute);
  }

  // IAudioEndpointVolume - exact vtable order is essential:
  //   RegisterControlChangeNotify, UnregisterControlChangeNotify, GetChannelCount,
  //   SetMasterVolumeLevel, SetMasterVolumeLevelScalar, GetMasterVolumeLevel,
  //   GetMasterVolumeLevelScalar, SetChannelVolumeLevel, SetChannelVolumeLevelScalar,
  //   GetChannelVolumeLevel, GetChannelVolumeLevelScalar, SetMute, GetMute,
  //   GetVolumeStepInfo, VolumeStepUp, VolumeStepDown, QueryHardwareSupport, GetVolumeRange
  [ComImport, Guid("5CDF2C82-841E-4546-9722-0CF74078229A"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
  internal interface IAudioEndpointVolume
  {
    [PreserveSig] int RegisterControlChangeNotify(IntPtr pNotify);
    [PreserveSig] int UnregisterControlChangeNotify(IntPtr pNotify);
    [PreserveSig] int GetChannelCount(out uint pnChannelCount);
    [PreserveSig] int SetMasterVolumeLevel(float fLevelDB, ref Guid pguidEventContext);
    [PreserveSig] int SetMasterVolumeLevelScalar(float fLevel, ref Guid pguidEventContext);
    [PreserveSig] int GetMasterVolumeLevel(out float pfLevelDB);
    [PreserveSig] int GetMasterVolumeLevelScalar(out float pfLevel);
    [PreserveSig] int SetChannelVolumeLevel(uint nChannel, float fLevelDB, ref Guid pguidEventContext);
    [PreserveSig] int SetChannelVolumeLevelScalar(uint nChannel, float fLevel, ref Guid pguidEventContext);
    [PreserveSig] int GetChannelVolumeLevel(uint nChannel, out float pfLevelDB);
    [PreserveSig] int GetChannelVolumeLevelScalar(uint nChannel, out float pfLevel);
    [PreserveSig] int SetMute([MarshalAs(UnmanagedType.Bool)] bool bMute, ref Guid pguidEventContext);
    [PreserveSig] int GetMute([MarshalAs(UnmanagedType.Bool)] out bool pbMute);
    [PreserveSig] int GetVolumeStepInfo(out uint pnStep, out uint pnStepCount);
    [PreserveSig] int VolumeStepUp(ref Guid pguidEventContext);
    [PreserveSig] int VolumeStepDown(ref Guid pguidEventContext);
    [PreserveSig] int QueryHardwareSupport(out uint pdwHardwareSupportMask);
    [PreserveSig] int GetVolumeRange(out float pflVolumeMindB, out float pflVolumeMaxdB, out float pflVolumeIncrementdB);
  }

  // ==========================================================================
  // Small utilities: COM release, HRESULT formatting, safe ASCII stdout
  // ==========================================================================

  /// <summary>Translates one string to a single-line printable ASCII fragment.</summary>
  internal static class Text
  {
    public static string Asc(string s)
    {
      if (s == null) return "";
      StringBuilder sb = new StringBuilder(s.Length);
      for (int i = 0; i < s.Length; i++)
      {
        char c = s[i];
        if (c >= 0x20 && c <= 0x7E) sb.Append(c);
        else sb.Append('?');
      }
      return sb.ToString();
    }
  }

  /// <summary>Stdout writer that never throws (a closed stdout must not stop restore).</summary>
  internal static class Out
  {
    private static readonly object Gate = new object();
    private static Stream stream;
    private static bool disabled;

    static Out()
    {
      try
      {
        stream = Console.OpenStandardOutput();
      }
      catch (Exception)
      {
        stream = null;
        disabled = true;
      }
    }

    public static void Line(string text)
    {
      lock (Gate)
      {
        if (disabled || stream == null) return;
        try
        {
          byte[] bytes = Encoding.ASCII.GetBytes((text ?? "") + "\r\n");
          stream.Write(bytes, 0, bytes.Length);
          stream.Flush();
        }
        catch (Exception)
        {
          // Broken pipe / closed handle: drop output for the rest of the run.
          disabled = true;
          try { stream.Dispose(); } catch (Exception) { }
          stream = null;
        }
      }
    }

    public static void ErrorLine(string text)
    {
      try
      {
        Console.Error.WriteLine(text ?? "");
        Console.Error.Flush();
      }
      catch (Exception)
      {
      }
    }
  }

  internal static class Audio
  {
    public const int DEVICE_STATE_ACTIVE = 1;
    public const uint CLSCTX_ALL = 23; // INPROC_SERVER | INPROC_HANDLER | LOCAL_SERVER | REMOTE_SERVER

    public static readonly Guid IID_IAudioSessionManager2 = new Guid("77AA99A0-1BD6-484F-8BC7-2C654C9A9B6F");
    public static readonly Guid IID_IAudioEndpointVolume = new Guid("5CDF2C82-841E-4546-9722-0CF74078229A");

    // AUDCLNT_S_NO_SINGLE_PROCESS: GetProcessId cannot name a single owner
    // (e.g. the system-sounds session); it is a success-severity code, not an error.
    public const int HR_NO_SINGLE_PROCESS = unchecked((int)0x0889000D);

    /// <summary>Releases a COM RCW and all interface pointers cached on it (call once per RCW).</summary>
    public static void Release(object comObject)
    {
      if (comObject == null) return;
      try { Marshal.FinalReleaseComObject(comObject); }
      catch (Exception) { }
    }

    public static string Hex(int hr)
    {
      return "0x" + ((uint)hr).ToString("X8", CultureInfo.InvariantCulture);
    }

    /// <summary>
    /// Endpoint id prefix of a session instance identifier.  The instance id has the
    /// shape "{endpoint-id}|\\Device\\...\\app.exe%b{...}|1%b&lt;pid&gt;".
    /// </summary>
    public static string EndpointPrefix(string instanceId)
    {
      if (string.IsNullOrEmpty(instanceId)) return null;
      int bar = instanceId.IndexOf('|');
      if (bar <= 0) return null;
      return instanceId.Substring(0, bar);
    }

    /// <summary>
    /// Extracts the executable base name (without .exe) from a session instance
    /// identifier.  This is the fallback identification path when the process
    /// list is not fully visible (e.g. restricted tokens/sandboxes) and is also
    /// a useful cross-check for the PID lookup.
    /// </summary>
    public static string ExeNameFromInstanceId(string instanceId)
    {
      if (string.IsNullOrEmpty(instanceId)) return null;
      int bar = instanceId.IndexOf('|');
      if (bar < 0 || bar + 1 >= instanceId.Length) return null;
      string rest = instanceId.Substring(bar + 1);
      int pct = rest.IndexOf("%b", StringComparison.Ordinal);
      if (pct >= 0) rest = rest.Substring(0, pct);
      if (rest.Length == 0) return null;
      char first = rest[0];
      if (first == '#' || first == '@' || first == '%') return null; // system sounds / packed / unknown
      int slash = rest.LastIndexOfAny(new char[] { '\\', '/' });
      string file = slash >= 0 ? rest.Substring(slash + 1) : rest;
      if (file.EndsWith(".exe", StringComparison.OrdinalIgnoreCase))
        file = file.Substring(0, file.Length - 4);
      if (file.Length == 0) return null;
      return file;
    }

    /// <summary>HRESULTs that mean "the endpoint / device no longer exists".</summary>
    public static bool IsNotFoundHr(int hr)
    {
      // ERROR_NOT_FOUND, ERROR_FILE_NOT_FOUND, ERROR_PATH_NOT_FOUND
      return hr == unchecked((int)0x80070490)
          || hr == unchecked((int)0x80070002)
          || hr == unchecked((int)0x80070003);
    }

    /// <summary>
    /// SetMute succeeds with S_OK (changed) or S_FALSE (state was already the
    /// requested one, e.g. IAudioEndpointVolume::SetMute when nothing changed).
    /// Both mean the requested mute state now holds.
    /// </summary>
    public static bool SetMuteOk(int hr)
    {
      return hr == 0 || hr == 1;
    }
  }

  // ==========================================================================
  // State file
  // ==========================================================================

  internal static class StateFile
  {
    public const string Header = "SPELLLEARN-LISTENING-STATE v1";

    /// <summary>
    /// Reads and validates the state file.  Returns false when the file is not a
    /// well-formed state file (the caller decides whether to keep/delete it).
    /// </summary>
    public static bool Read(string path, out List<string> renderIds, out List<string> captureIds, out string error)
    {
      renderIds = new List<string>();
      captureIds = new List<string>();
      error = null;

      string text;
      try
      {
        text = File.ReadAllText(path, Encoding.UTF8);
      }
      catch (Exception ex)
      {
        error = "read-failed: " + ex.GetType().Name + ": " + ex.Message;
        return false;
      }

      string[] lines = text.Replace("\r\n", "\n").Replace('\r', '\n').Split('\n');
      int index = 0;
      while (index < lines.Length && lines[index].Trim().Length == 0) index++;
      if (index >= lines.Length)
      {
        error = "empty-file";
        return false;
      }

      string headerLine = lines[index].Trim();
      if (headerLine.Length > 0 && headerLine[0] == '\uFEFF') headerLine = headerLine.Substring(1).Trim();
      if (headerLine != Header)
      {
        error = "bad-header";
        return false;
      }

      HashSet<string> renderSeen = new HashSet<string>(StringComparer.Ordinal);
      HashSet<string> captureSeen = new HashSet<string>(StringComparer.Ordinal);
      for (index++; index < lines.Length; index++)
      {
        string line = lines[index].Trim();
        if (line.Length == 0) continue;
        int split = -1;
        for (int i = 0; i < line.Length; i++)
        {
          if (line[i] == ' ' || line[i] == '\t') { split = i; break; }
        }
        if (split <= 0)
        {
          error = "malformed-line-" + (index + 1);
          return false;
        }
        string kind = line.Substring(0, split);
        string payload = line.Substring(split + 1).Trim();
        if (payload.Length == 0)
        {
          error = "empty-payload-line-" + (index + 1);
          return false;
        }
        string decoded;
        try
        {
          decoded = Encoding.UTF8.GetString(Convert.FromBase64String(payload));
        }
        catch (Exception)
        {
          error = "bad-base64-line-" + (index + 1);
          return false;
        }
        if (decoded.Length == 0)
        {
          error = "empty-id-line-" + (index + 1);
          return false;
        }
        if (kind == "render")
        {
          if (renderSeen.Add(decoded)) renderIds.Add(decoded);
        }
        else if (kind == "capture")
        {
          if (captureSeen.Add(decoded)) captureIds.Add(decoded);
        }
        else
        {
          error = "unknown-record-line-" + (index + 1);
          return false;
        }
      }
      return true;
    }

    /// <summary>Builds the deterministic state-file text (sorted ids, base64 payloads).</summary>
    public static string Build(IEnumerable<string> renderIds, IEnumerable<string> captureIds)
    {
      List<string> renders = new List<string>();
      if (renderIds != null) foreach (string id in renderIds) if (!string.IsNullOrEmpty(id)) renders.Add(id);
      renders.Sort(StringComparer.Ordinal);
      List<string> captures = new List<string>();
      if (captureIds != null) foreach (string id in captureIds) if (!string.IsNullOrEmpty(id)) captures.Add(id);
      captures.Sort(StringComparer.Ordinal);

      StringBuilder sb = new StringBuilder();
      sb.Append(Header).Append('\n');
      foreach (string id in renders)
      {
        sb.Append("render ").Append(Convert.ToBase64String(Encoding.UTF8.GetBytes(id))).Append('\n');
      }
      foreach (string id in captures)
      {
        sb.Append("capture ").Append(Convert.ToBase64String(Encoding.UTF8.GetBytes(id))).Append('\n');
      }
      return sb.ToString();
    }

    /// <summary>
    /// Atomic write: temp file in the same directory, flushed to disk, then
    /// replaced/renamed over the destination.  A crash can leave either the old
    /// or the new complete file, never a truncated one.
    /// </summary>
    public static void WriteAtomic(string path, string content)
    {
      string full = Path.GetFullPath(path);
      string dir = Path.GetDirectoryName(full);
      if (!string.IsNullOrEmpty(dir) && !Directory.Exists(dir)) Directory.CreateDirectory(dir);

      string tmp = full + ".tmp-" + Process.GetCurrentProcess().Id.ToString(CultureInfo.InvariantCulture)
                 + "-" + Environment.TickCount.ToString(CultureInfo.InvariantCulture);
      byte[] bytes = Encoding.ASCII.GetBytes(content);
      try
      {
        using (FileStream fs = new FileStream(tmp, FileMode.Create, FileAccess.Write, FileShare.None))
        {
          fs.Write(bytes, 0, bytes.Length);
          fs.Flush(true);
        }
        if (File.Exists(full))
        {
          try
          {
            File.Replace(tmp, full, null, true);
          }
          catch (Exception)
          {
            // Some file systems do not support ReplaceFile; fall back to delete+move.
            File.Delete(full);
            File.Move(tmp, full);
          }
        }
        else
        {
          File.Move(tmp, full);
        }
      }
      finally
      {
        try { if (File.Exists(tmp)) File.Delete(tmp); } catch (Exception) { }
      }
    }

    /// <summary>Deletes the state file (no-op if absent).  Returns false when it still exists.</summary>
    public static bool Delete(string path)
    {
      try
      {
        if (File.Exists(path)) File.Delete(path);
        if (File.Exists(path))
        {
          Out.Line("ERROR state-delete path=" + Text.Asc(path) + " reason=still-exists");
          return false;
        }
        return true;
      }
      catch (Exception ex)
      {
        Out.Line("ERROR state-delete path=" + Text.Asc(path) + " " + Text.Asc(ex.GetType().Name) + ": " + Text.Asc(ex.Message));
        return false;
      }
    }
  }

  // ==========================================================================
  // Restore engine (shared by watch release, watch stale-state restore, recover)
  // ==========================================================================

  internal sealed class RestoreOutcome
  {
    public readonly List<string> FailedRender = new List<string>();
    public readonly List<string> FailedCapture = new List<string>();
    public int RenderRestored;
    public int RenderGone;
    public int CaptureRestored;
    public int CaptureGone;

    public int UnresolvedCount
    {
      get { return FailedRender.Count + FailedCapture.Count; }
    }
  }

  internal static class RestoreEngine
  {
    /// <summary>
    /// Best-effort restore of recorded mute states.  Anything that still exists is
    /// un-muted; anything that has vanished is counted as gone.  Records that could
    /// not be verified/restored (device enumerate/activate/mute failures) are
    /// returned in FailedRender / FailedCapture so the caller can keep them in the
    /// state file for a later retry.
    /// </summary>
    public static RestoreOutcome RestoreRecords(IMMDeviceEnumerator enumerator, IList<string> renderIds, IList<string> captureIds)
    {
      RestoreOutcome outcome = new RestoreOutcome();
      if (enumerator == null)
      {
        if (renderIds != null) foreach (string id in renderIds) if (!string.IsNullOrEmpty(id)) outcome.FailedRender.Add(id);
        if (captureIds != null) foreach (string id in captureIds) if (!string.IsNullOrEmpty(id)) outcome.FailedCapture.Add(id);
        return outcome;
      }
      RestoreRender(enumerator, renderIds, outcome);
      RestoreCapture(enumerator, captureIds, outcome);
      return outcome;
    }

    private static void RestoreRender(IMMDeviceEnumerator enumerator, IList<string> renderIds, RestoreOutcome outcome)
    {
      HashSet<string> remaining = new HashSet<string>(StringComparer.Ordinal);
      if (renderIds != null)
      {
        foreach (string id in renderIds) if (!string.IsNullOrEmpty(id)) remaining.Add(id);
      }
      if (remaining.Count == 0) return;

      bool collectionOk = false;
      bool countOk = false;
      bool endpointListComplete = true;
      HashSet<string> activeEndpoints = new HashSet<string>(StringComparer.Ordinal);
      HashSet<string> checkedEndpoints = new HashSet<string>(StringComparer.Ordinal);
      IMMDeviceCollection col = null;
      try
      {
        IMMDeviceCollection c;
        int hr = enumerator.EnumAudioEndpoints(EDataFlow.eRender, Audio.DEVICE_STATE_ACTIVE, out c);
        if (hr == 0 && c != null)
        {
          col = c;
          collectionOk = true;
          int epCount;
          hr = col.GetCount(out epCount);
          if (hr == 0)
          {
            countOk = true;
            for (int e = 0; e < epCount; e++)
            {
              IMMDevice dev = null;
              object mgrObj = null;
              IAudioSessionEnumerator sessions = null;
              try
              {
                hr = col.Item(e, out dev);
                if (hr != 0 || dev == null) { endpointListComplete = false; continue; }
                string epId = null;
                hr = dev.GetId(out epId);
                if (hr != 0 || string.IsNullOrEmpty(epId)) { endpointListComplete = false; epId = null; }
                if (epId != null) activeEndpoints.Add(epId);

                Guid iid = Audio.IID_IAudioSessionManager2;
                hr = dev.Activate(ref iid, Audio.CLSCTX_ALL, IntPtr.Zero, out mgrObj);
                if (hr != 0 || mgrObj == null) continue;
                IAudioSessionManager2 mgr = (IAudioSessionManager2)mgrObj;
                hr = mgr.GetSessionEnumerator(out sessions);
                if (hr != 0 || sessions == null) continue;
                int sc;
                hr = sessions.GetCount(out sc);
                if (hr != 0) continue;
                if (epId != null) checkedEndpoints.Add(epId);

                for (int i = 0; i < sc; i++)
                {
                  IAudioSessionControl ctl = null;
                  try
                  {
                    hr = sessions.GetSession(i, out ctl);
                    if (hr != 0 || ctl == null) continue;
                    IAudioSessionControl2 c2 = ctl as IAudioSessionControl2;
                    ISimpleAudioVolume vol = ctl as ISimpleAudioVolume;
                    if (c2 == null || vol == null) continue;
                    string sessionIid;
                    hr = c2.GetSessionInstanceIdentifier(out sessionIid);
                    if (hr != 0 || string.IsNullOrEmpty(sessionIid)) continue;
                    if (!remaining.Contains(sessionIid)) continue;

                    Guid ctx = Guid.Empty;
                    int mhr = vol.SetMute(false, ref ctx);
                    remaining.Remove(sessionIid);
                    if (Audio.SetMuteOk(mhr))
                    {
                      outcome.RenderRestored++;
                    }
                    else
                    {
                      outcome.FailedRender.Add(sessionIid);
                      Out.Line("ERROR restore-render instance=" + Text.Asc(sessionIid) + " hr=" + Audio.Hex(mhr));
                    }
                  }
                  finally
                  {
                    Audio.Release(ctl);
                  }
                }
              }
              finally
              {
                Audio.Release(sessions);
                Audio.Release(mgrObj);
                Audio.Release(dev);
              }
            }
          }
        }
      }
      catch (Exception ex)
      {
        Out.Line("ERROR restore-render-scan " + Text.Asc(ex.GetType().Name) + ": " + Text.Asc(ex.Message));
      }
      finally
      {
        Audio.Release(col);
      }

      // Anything left was not found on a checked endpoint.  It is "gone" only when
      // we are sure the endpoint was enumerated and the session was not there.
      foreach (string id in remaining)
      {
        string ep = Audio.EndpointPrefix(id);
        if (collectionOk && countOk && ep != null && checkedEndpoints.Contains(ep))
        {
          outcome.RenderGone++;
        }
        else if (collectionOk && countOk && endpointListComplete && ep != null && !activeEndpoints.Contains(ep))
        {
          outcome.RenderGone++; // endpoint is no longer active -> its sessions are gone
        }
        else
        {
          outcome.FailedRender.Add(id);
          Out.Line("ERROR restore-render-unresolved instance=" + Text.Asc(id));
        }
      }
    }

    private static void RestoreCapture(IMMDeviceEnumerator enumerator, IList<string> captureIds, RestoreOutcome outcome)
    {
      HashSet<string> ids = new HashSet<string>(StringComparer.Ordinal);
      if (captureIds != null)
      {
        foreach (string id in captureIds) if (!string.IsNullOrEmpty(id)) ids.Add(id);
      }
      foreach (string id in ids)
      {
        IMMDevice dev = null;
        object epObj = null;
        try
        {
          IMMDevice d;
          int hr = enumerator.GetDevice(id, out d);
          if (hr != 0 || d == null)
          {
            if (Audio.IsNotFoundHr(hr))
            {
              outcome.CaptureGone++;
            }
            else
            {
              outcome.FailedCapture.Add(id);
              Out.Line("ERROR restore-capture-open endpoint=" + Text.Asc(id) + " hr=" + Audio.Hex(hr));
            }
            continue;
          }
          dev = d;

          Guid iid = Audio.IID_IAudioEndpointVolume;
          hr = dev.Activate(ref iid, Audio.CLSCTX_ALL, IntPtr.Zero, out epObj);
          if (hr != 0 || epObj == null)
          {
            if (Audio.IsNotFoundHr(hr))
            {
              outcome.CaptureGone++;
            }
            else
            {
              outcome.FailedCapture.Add(id);
              Out.Line("ERROR restore-capture-activate endpoint=" + Text.Asc(id) + " hr=" + Audio.Hex(hr));
            }
            continue;
          }

          IAudioEndpointVolume ep = (IAudioEndpointVolume)epObj;
          Guid ctx = Guid.Empty;
          int mhr = ep.SetMute(false, ref ctx);
          if (Audio.SetMuteOk(mhr))
          {
            outcome.CaptureRestored++;
          }
          else
          {
            outcome.FailedCapture.Add(id);
            Out.Line("ERROR restore-capture-unmute endpoint=" + Text.Asc(id) + " hr=" + Audio.Hex(mhr));
          }
        }
        catch (Exception ex)
        {
          outcome.FailedCapture.Add(id);
          Out.Line("ERROR restore-capture-exception endpoint=" + Text.Asc(id) + " "
                   + Text.Asc(ex.GetType().Name) + ": " + Text.Asc(ex.Message));
        }
        finally
        {
          Audio.Release(epObj);
          Audio.Release(dev);
        }
      }
    }
  }

  // ==========================================================================
  // Suppressor: watch mode state machine
  // ==========================================================================

  internal sealed class SessionInfo
  {
    public readonly string InstanceId;
    public readonly uint Pid;
    public readonly string ProcessName;

    public SessionInfo(string instanceId, uint pid, string processName)
    {
      InstanceId = instanceId;
      Pid = pid;
      ProcessName = processName;
    }
  }

  internal sealed class PendingRender
  {
    public readonly SessionInfo Info;
    public readonly IAudioSessionControl Root;
    public readonly ISimpleAudioVolume Volume;

    public PendingRender(SessionInfo info, IAudioSessionControl root, ISimpleAudioVolume volume)
    {
      Info = info;
      Root = root;
      Volume = volume;
    }
  }

  internal sealed class PendingCapture
  {
    public readonly string EndpointId;
    public readonly object Root;
    public readonly IAudioEndpointVolume Volume;

    public PendingCapture(string endpointId, object root, IAudioEndpointVolume volume)
    {
      EndpointId = endpointId;
      Root = root;
      Volume = volume;
    }
  }

  internal sealed class Suppressor
  {
    private readonly string statePath;
    private readonly int pollMs;
    private readonly List<string> targetList;
    private readonly HashSet<string> targetSet;
    private readonly IMMDeviceEnumerator enumerator;
    private readonly ManualResetEvent releaseEvent;

    // Render sessions we muted (were unmuted before) -> originals to restore to false.
    private readonly Dictionary<string, SessionInfo> trackedRender = new Dictionary<string, SessionInfo>(StringComparer.Ordinal);
    // Render sessions that were already muted before we looked: never touched, never recorded.
    private readonly HashSet<string> ignoredRenderMuted = new HashSet<string>(StringComparer.Ordinal);
    // Executables whose render session was muted by us and then vanished while
    // still muted.  Windows 10/11 persist per-app mute preferences, so a fresh
    // session of the same exe may start out muted; such a session is adopted
    // (original state unmuted) instead of being mistaken for a pre-muted one.
    private readonly HashSet<string> mutedVanishedExes = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
    // Capture endpoints we muted (were unmuted before) -> originals to restore to false.
    private readonly Dictionary<string, string> trackedCapture = new Dictionary<string, string>(StringComparer.Ordinal);
    // Capture endpoints that were already muted when first seen: never touched, never recorded.
    private readonly HashSet<string> ignoredCapture = new HashSet<string>(StringComparer.Ordinal);

    private readonly HashSet<string> errorsLogged = new HashSet<string>(StringComparer.Ordinal);
    private bool micEngaged;

    public Suppressor(string statePath, int pollMs, IList<string> processNames, ManualResetEvent releaseEvent)
    {
      this.statePath = statePath;
      this.pollMs = pollMs;
      this.releaseEvent = releaseEvent;

      targetList = new List<string>();
      targetSet = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
      for (int i = 0; i < processNames.Count; i++)
      {
        string name = processNames[i];
        if (name == null) continue;
        name = name.Trim();
        if (name.EndsWith(".exe", StringComparison.OrdinalIgnoreCase)) name = name.Substring(0, name.Length - 4);
        name = name.Trim();
        if (name.Length == 0) continue;
        if (targetSet.Add(name)) targetList.Add(name);
      }

      enumerator = (IMMDeviceEnumerator)new MMDeviceEnumeratorComObject();
    }

    private void ErrorOnce(string key, string line)
    {
      if (errorsLogged.Add(key)) Out.Line(line);
    }

    private bool IsTarget(string name)
    {
      return !string.IsNullOrEmpty(name) && targetSet.Contains(name);
    }

    private string TargetsCsv()
    {
      return string.Join(",", targetList.ToArray());
    }

    private bool WriteStateSafe()
    {
      string content = StateFile.Build(trackedRender.Keys, trackedCapture.Keys);
      try
      {
        StateFile.WriteAtomic(statePath, content);
        return true;
      }
      catch (Exception ex)
      {
        Out.Line("ERROR state-write path=" + Text.Asc(statePath) + " "
                 + Text.Asc(ex.GetType().Name) + ": " + Text.Asc(ex.Message));
        return false;
      }
    }

    private static string ResolveProcessName(uint pid, Dictionary<uint, string> cache)
    {
      if (pid == 0) return null; // system sounds / no owning process
      string name;
      if (cache.TryGetValue(pid, out name)) return name;
      name = null;
      try
      {
        using (Process p = Process.GetProcessById((int)pid))
        {
          name = p.ProcessName;
        }
      }
      catch (Exception)
      {
        name = null;
      }
      if (!string.IsNullOrEmpty(name) && name.EndsWith(".exe", StringComparison.OrdinalIgnoreCase))
        name = name.Substring(0, name.Length - 4);
      cache[pid] = name;
      return name;
    }

    // ------------------------------------------------------------------------
    // watch entry point
    // ------------------------------------------------------------------------

    public int Run()
    {
      // 1. Restore stale state (if any) from a previous crashed run, then start fresh.
      if (File.Exists(statePath))
      {
        List<string> staleRender;
        List<string> staleCapture;
        string readError;
        if (!StateFile.Read(statePath, out staleRender, out staleCapture, out readError))
        {
          Out.Line("ERROR stale-state-invalid path=" + Text.Asc(statePath) + " reason=" + Text.Asc(readError) + " action=delete");
          try { File.Delete(statePath); }
          catch (Exception ex) { Out.Line("ERROR stale-state-delete path=" + Text.Asc(statePath) + " " + Text.Asc(ex.Message)); }
        }
        else
        {
          Out.Line("INFO stale-state found render=" + staleRender.Count + " capture=" + staleCapture.Count
                   + " path=" + Text.Asc(statePath));
          RestoreOutcome ro = RestoreEngine.RestoreRecords(enumerator, staleRender, staleCapture);
          // Adopt records that could not be confirmed/restored so they are retried
          // and stay in the state file until resolved.
          foreach (string id in ro.FailedRender)
          {
            if (!trackedRender.ContainsKey(id)) trackedRender[id] = new SessionInfo(id, 0, "stale");
          }
          foreach (string id in ro.FailedCapture)
          {
            if (!trackedCapture.ContainsKey(id)) trackedCapture[id] = id;
          }
          Out.Line("INFO stale-restored render=" + ro.RenderRestored + " render-gone=" + ro.RenderGone
                   + " capture=" + ro.CaptureRestored + " capture-gone=" + ro.CaptureGone
                   + " unresolved=" + ro.UnresolvedCount);
        }
      }

      // 2. Fresh state file for this run (header-only until something gets muted).
      WriteStateSafe();
      Out.Line("READY processes=" + TargetsCsv() + " poll-ms=" + pollMs + " state=" + Text.Asc(statePath));

      // 3. Poll until release line / stdin EOF / Ctrl+C.
      try
      {
        while (!releaseEvent.WaitOne(0))
        {
          try
          {
            Poll();
          }
          catch (Exception ex)
          {
            ErrorOnce("poll-exception", "ERROR poll " + Text.Asc(ex.GetType().Name) + ": " + Text.Asc(ex.Message) + " (will continue)");
          }
          if (releaseEvent.WaitOne(pollMs)) break;
        }
      }
      catch (Exception ex)
      {
        Out.Line("ERROR loop " + Text.Asc(ex.GetType().Name) + ": " + Text.Asc(ex.Message));
      }

      // 4. Restore everything we changed and remove the state file.
      return ReleaseAndRestore() ? 0 : 1;
    }

    private bool ReleaseAndRestore()
    {
      List<string> renderIds = new List<string>(trackedRender.Keys);
      List<string> captureIds = new List<string>(trackedCapture.Keys);
      Out.Line("INFO release render=" + renderIds.Count + " capture=" + captureIds.Count);

      RestoreOutcome ro;
      try
      {
        ro = RestoreEngine.RestoreRecords(enumerator, renderIds, captureIds);
      }
      catch (Exception ex)
      {
        ro = new RestoreOutcome();
        foreach (string id in renderIds) ro.FailedRender.Add(id);
        foreach (string id in captureIds) ro.FailedCapture.Add(id);
        Out.Line("ERROR restore " + Text.Asc(ex.GetType().Name) + ": " + Text.Asc(ex.Message));
      }

      if (ro.UnresolvedCount == 0)
      {
        if (!StateFile.Delete(statePath)) return false;
        trackedRender.Clear();
        trackedCapture.Clear();
        Out.Line("RESTORED render=" + ro.RenderRestored + " render-gone=" + ro.RenderGone
                 + " capture=" + ro.CaptureRestored + " capture-gone=" + ro.CaptureGone);
        return true;
      }

      // Keep only the records that still need attention so `recover` (or the next
      // watch start) can retry them.
      try
      {
        StateFile.WriteAtomic(statePath, StateFile.Build(ro.FailedRender, ro.FailedCapture));
      }
      catch (Exception ex)
      {
        Out.Line("ERROR state-write path=" + Text.Asc(statePath) + " "
                 + Text.Asc(ex.GetType().Name) + ": " + Text.Asc(ex.Message));
      }
      Out.Line("ERROR restore-incomplete render=" + ro.FailedRender.Count
               + " capture=" + ro.FailedCapture.Count + " state=" + Text.Asc(statePath));
      return false;
    }

    // ------------------------------------------------------------------------
    // one poll: render sessions first, then capture endpoints when engaged
    // ------------------------------------------------------------------------

    private void Poll()
    {
      Dictionary<uint, string> procCache = new Dictionary<uint, string>();
      List<PendingRender> pendingRender = new List<PendingRender>();
      bool renderPruneOk = false;
      bool renderChanged = false;
      int targetSessionsSeen = 0;

      IMMDeviceCollection col = null;
      try
      {
        IMMDeviceCollection c;
        int hr = enumerator.EnumAudioEndpoints(EDataFlow.eRender, Audio.DEVICE_STATE_ACTIVE, out c);
        if (hr != 0 || c == null)
        {
          ErrorOnce("enum-render", "ERROR enum-render hr=" + Audio.Hex(hr) + " (will retry)");
        }
        else
        {
          col = c;
          int epCount;
          hr = col.GetCount(out epCount);
          if (hr != 0)
          {
            ErrorOnce("render-count", "ERROR render-endpoint-count hr=" + Audio.Hex(hr) + " (will retry)");
            epCount = 0;
          }
          else
          {
            renderPruneOk = true;
          }

          HashSet<string> activeRender = new HashSet<string>(StringComparer.Ordinal);
          HashSet<string> checkedRender = new HashSet<string>(StringComparer.Ordinal);
          Dictionary<string, SessionInfo> presentRender = new Dictionary<string, SessionInfo>(StringComparer.Ordinal);

          for (int e = 0; e < epCount; e++)
          {
            IMMDevice dev = null;
            object mgrObj = null;
            IAudioSessionEnumerator sessions = null;
            try
            {
              hr = col.Item(e, out dev);
              if (hr != 0 || dev == null)
              {
                ErrorOnce("render-item:" + e, "ERROR render-endpoint-item index=" + e + " hr=" + Audio.Hex(hr));
                continue;
              }
              string epId = null;
              hr = dev.GetId(out epId);
              if (hr != 0 || string.IsNullOrEmpty(epId))
              {
                ErrorOnce("render-endpoint-id:" + e, "ERROR render-endpoint-id index=" + e + " hr=" + Audio.Hex(hr));
                epId = null;
              }
              if (epId != null) activeRender.Add(epId);

              Guid iid = Audio.IID_IAudioSessionManager2;
              hr = dev.Activate(ref iid, Audio.CLSCTX_ALL, IntPtr.Zero, out mgrObj);
              if (hr != 0 || mgrObj == null)
              {
                ErrorOnce("render-activate:" + (epId ?? ("#" + e)),
                          "ERROR render-activate endpoint=" + Text.Asc(epId) + " hr=" + Audio.Hex(hr) + " (will retry)");
                continue;
              }
              IAudioSessionManager2 mgr = (IAudioSessionManager2)mgrObj;
              hr = mgr.GetSessionEnumerator(out sessions);
              if (hr != 0 || sessions == null)
              {
                ErrorOnce("render-session-enumerator:" + (epId ?? ("#" + e)),
                          "ERROR render-session-enumerator endpoint=" + Text.Asc(epId) + " hr=" + Audio.Hex(hr));
                continue;
              }
              int sc;
              hr = sessions.GetCount(out sc);
              if (hr != 0)
              {
                ErrorOnce("render-session-count:" + (epId ?? ("#" + e)),
                          "ERROR render-session-count endpoint=" + Text.Asc(epId) + " hr=" + Audio.Hex(hr));
                continue;
              }
              if (epId != null) checkedRender.Add(epId);

              for (int i = 0; i < sc; i++)
              {
                IAudioSessionControl ctl = null;
                bool keepForPending = false;
                try
                {
                  hr = sessions.GetSession(i, out ctl);
                  if (hr != 0 || ctl == null)
                  {
                    ErrorOnce("render-get-session:" + (epId ?? "?") + ":" + i,
                              "ERROR render-get-session endpoint=" + Text.Asc(epId) + " index=" + i + " hr=" + Audio.Hex(hr));
                    continue;
                  }
                  IAudioSessionControl2 c2 = ctl as IAudioSessionControl2;
                  ISimpleAudioVolume vol = ctl as ISimpleAudioVolume;
                  if (c2 == null || vol == null)
                  {
                    ErrorOnce("render-session-qi", "ERROR render-session-qi (IAudioSessionControl2/ISimpleAudioVolume unavailable)");
                    continue;
                  }

                  uint pid = 0;
                  hr = c2.GetProcessId(out pid);
                  if (hr == Audio.HR_NO_SINGLE_PROCESS)
                  {
                    pid = 0; // session has no single owning process (e.g. system sounds)
                  }
                  else if (hr != 0)
                  {
                    ErrorOnce("render-get-pid", "ERROR render-get-pid hr=" + Audio.Hex(hr));
                    continue;
                  }
                  string sessionIid = null;
                  hr = c2.GetSessionInstanceIdentifier(out sessionIid);
                  if (hr != 0 || string.IsNullOrEmpty(sessionIid)) sessionIid = null;

                  string proc = ResolveProcessName(pid, procCache);
                  string exeFromIid = Audio.ExeNameFromInstanceId(sessionIid);
                  string display = proc ?? exeFromIid ?? "?";
                  bool isTracked = sessionIid != null && trackedRender.ContainsKey(sessionIid);
                  bool isIgnored = sessionIid != null && ignoredRenderMuted.Contains(sessionIid);
                  bool isTarget = pid != 0 && (IsTarget(proc) || IsTarget(exeFromIid));

                  if (!isTarget && !isTracked && !isIgnored) continue;
                  if (isTarget) targetSessionsSeen++;

                  if (sessionIid == null)
                  {
                    if (isTarget)
                    {
                      ErrorOnce("render-no-iid:" + pid,
                                "ERROR render-session-without-instance-id pid=" + pid + " proc=" + Text.Asc(display));
                    }
                    continue;
                  }

                  SessionInfo info = new SessionInfo(sessionIid, pid, display);
                  if (isTracked)
                  {
                    // Already ours: keep it muted for the whole listening period.
                    bool muted;
                    hr = vol.GetMute(out muted);
                    if (hr != 0)
                    {
                      ErrorOnce("render-getmute:" + sessionIid,
                                "ERROR render-getmute pid=" + pid + " proc=" + Text.Asc(display) + " hr=" + Audio.Hex(hr));
                    }
                    else if (!muted)
                    {
                      Guid ctx = Guid.Empty;
                      int mhr = vol.SetMute(true, ref ctx);
                      if (Audio.SetMuteOk(mhr))
                        Out.Line("MUTED render-again pid=" + pid + " proc=" + Text.Asc(display) + " instance=" + Text.Asc(sessionIid));
                      else
                        ErrorOnce("render-remute:" + sessionIid,
                                  "ERROR render-remute pid=" + pid + " proc=" + Text.Asc(display) + " hr=" + Audio.Hex(mhr));
                    }
                    trackedRender[sessionIid] = info;
                    presentRender[sessionIid] = info;
                  }
                  else if (isIgnored)
                  {
                    // Was already muted before we ever touched it; leave it alone.
                    presentRender[sessionIid] = info;
                  }
                  else
                  {
                    // New target session.
                    bool muted;
                    hr = vol.GetMute(out muted);
                    if (hr != 0)
                    {
                      ErrorOnce("render-getmute:" + sessionIid,
                                "ERROR render-getmute pid=" + pid + " proc=" + Text.Asc(display) + " hr=" + Audio.Hex(hr));
                      continue;
                    }
                    if (muted)
                    {
                      if (exeFromIid != null && mutedVanishedExes.Contains(exeFromIid))
                      {
                        // We muted an earlier session of this exe and it vanished
                        // while muted; Windows may have persisted the per-app mute,
                        // so this fresh session starts muted.  Its original state is
                        // unmuted: keep it muted during listening, record it and
                        // unmute it at release (which also clears the persisted
                        // preference).
                        trackedRender[sessionIid] = info;
                        presentRender[sessionIid] = info;
                        renderChanged = true;
                        Out.Line("INFO render-persisted-mute-adopted pid=" + pid + " proc=" + Text.Asc(display)
                                 + " exe=" + Text.Asc(exeFromIid) + " instance=" + Text.Asc(sessionIid));
                      }
                      else
                      {
                        ignoredRenderMuted.Add(sessionIid);
                        presentRender[sessionIid] = info;
                        Out.Line("INFO render-already-muted pid=" + pid + " proc=" + Text.Asc(display) + " instance=" + Text.Asc(sessionIid));
                      }
                    }
                    else
                    {
                      pendingRender.Add(new PendingRender(info, ctl, vol));
                      keepForPending = true;
                      presentRender[sessionIid] = info;
                    }
                  }
                }
                finally
                {
                  if (!keepForPending) Audio.Release(ctl);
                }
              }
            }
            finally
            {
              Audio.Release(sessions);
              Audio.Release(mgrObj);
              Audio.Release(dev);
            }
          }

          // Prune tracked render sessions that disappeared (only when the endpoint
          // enumeration can be trusted for their endpoint).
          if (renderPruneOk)
          {
            List<string> removeTracked = new List<string>();
            foreach (KeyValuePair<string, SessionInfo> kv in trackedRender)
            {
              if (presentRender.ContainsKey(kv.Key)) continue;
              string ep = Audio.EndpointPrefix(kv.Key);
              if (ep == null || checkedRender.Contains(ep) || !activeRender.Contains(ep)) removeTracked.Add(kv.Key);
            }
            foreach (string id in removeTracked)
            {
              SessionInfo info = trackedRender[id];
              trackedRender.Remove(id);
              renderChanged = true;
              string vanishedExe = Audio.ExeNameFromInstanceId(id);
              if (!string.IsNullOrEmpty(vanishedExe)) mutedVanishedExes.Add(vanishedExe);
              Out.Line("INFO render-session-gone pid=" + info.Pid + " proc=" + Text.Asc(info.ProcessName)
                       + " instance=" + Text.Asc(id));
            }
            List<string> removeIgnored = new List<string>();
            foreach (string id in ignoredRenderMuted)
            {
              if (presentRender.ContainsKey(id)) continue;
              string ep = Audio.EndpointPrefix(id);
              if (ep == null || checkedRender.Contains(ep) || !activeRender.Contains(ep)) removeIgnored.Add(id);
            }
            foreach (string id in removeIgnored) ignoredRenderMuted.Remove(id);
          }
        }
      }
      catch (Exception ex)
      {
        ErrorOnce("render-scan-exception",
                  "ERROR render-scan " + Text.Asc(ex.GetType().Name) + ": " + Text.Asc(ex.Message) + " (will retry)");
      }
      finally
      {
        Audio.Release(col);
      }

      // Apply pending render mutes.  Write-ahead: record intent in the state file
      // BEFORE muting, so a crash between mute and state update can never leave an
      // unrecorded muted session behind.
      if (pendingRender.Count > 0)
      {
        for (int i = 0; i < pendingRender.Count; i++)
        {
          trackedRender[pendingRender[i].Info.InstanceId] = pendingRender[i].Info;
        }
        WriteStateSafe();
        bool anyFailed = false;
        for (int i = 0; i < pendingRender.Count; i++)
        {
          PendingRender p = pendingRender[i];
          string id = p.Info.InstanceId;
          try
          {
            Guid ctx = Guid.Empty;
            int mhr = p.Volume.SetMute(true, ref ctx);
            if (Audio.SetMuteOk(mhr))
            {
              Out.Line("MUTED render pid=" + p.Info.Pid + " proc=" + Text.Asc(p.Info.ProcessName)
                       + " instance=" + Text.Asc(id));
            }
            else
            {
              anyFailed = true;
              trackedRender.Remove(id);
              ErrorOnce("render-mute:" + id,
                        "ERROR render-mute pid=" + p.Info.Pid + " proc=" + Text.Asc(p.Info.ProcessName)
                        + " hr=" + Audio.Hex(mhr));
            }
          }
          catch (Exception ex)
          {
            anyFailed = true;
            trackedRender.Remove(id);
            ErrorOnce("render-mute-ex:" + id,
                      "ERROR render-mute pid=" + p.Info.Pid + " proc=" + Text.Asc(p.Info.ProcessName)
                      + " " + Text.Asc(ex.GetType().Name) + ": " + Text.Asc(ex.Message));
          }
          finally
          {
            Audio.Release(p.Root);
          }
        }
        if (anyFailed) WriteStateSafe();
      }
      else if (renderChanged)
      {
        WriteStateSafe();
      }

      // Microphone suppression: engage as soon as at least one target process
      // session exists, then keep scanning (new capture endpoints get muted too).
      if (targetSessionsSeen > 0 && !micEngaged)
      {
        micEngaged = true;
        Out.Line("INFO discord-session-present count=" + targetSessionsSeen + " action=mute-capture");
      }
      if (micEngaged) EnsureCaptureMuted();
    }

    // ------------------------------------------------------------------------
    // capture endpoints (microphone): mute all active endpoints that are not
    // already muted, remember them, re-assert for the ones we muted.
    // ------------------------------------------------------------------------

    private void EnsureCaptureMuted()
    {
      List<PendingCapture> pending = new List<PendingCapture>();
      IMMDeviceCollection col = null;
      try
      {
        IMMDeviceCollection c;
        int hr = enumerator.EnumAudioEndpoints(EDataFlow.eCapture, Audio.DEVICE_STATE_ACTIVE, out c);
        if (hr != 0 || c == null)
        {
          ErrorOnce("enum-capture", "ERROR enum-capture hr=" + Audio.Hex(hr) + " (will retry)");
          return;
        }
        col = c;
        int n;
        hr = col.GetCount(out n);
        if (hr != 0)
        {
          ErrorOnce("capture-count", "ERROR capture-endpoint-count hr=" + Audio.Hex(hr) + " (will retry)");
          return;
        }

        HashSet<string> seen = new HashSet<string>(StringComparer.Ordinal);
        for (int i = 0; i < n; i++)
        {
          IMMDevice dev = null;
          object epObj = null;
          bool keepForPending = false;
          try
          {
            hr = col.Item(i, out dev);
            if (hr != 0 || dev == null)
            {
              ErrorOnce("capture-item:" + i, "ERROR capture-endpoint-item index=" + i + " hr=" + Audio.Hex(hr));
              continue;
            }
            string id = null;
            hr = dev.GetId(out id);
            if (hr != 0 || string.IsNullOrEmpty(id))
            {
              ErrorOnce("capture-endpoint-id:" + i, "ERROR capture-endpoint-id index=" + i + " hr=" + Audio.Hex(hr));
              continue;
            }
            seen.Add(id);

            Guid iid = Audio.IID_IAudioEndpointVolume;
            hr = dev.Activate(ref iid, Audio.CLSCTX_ALL, IntPtr.Zero, out epObj);
            if (hr != 0 || epObj == null)
            {
              ErrorOnce("capture-activate:" + id,
                        "ERROR capture-activate endpoint=" + Text.Asc(id) + " hr=" + Audio.Hex(hr) + " (will retry)");
              continue;
            }
            IAudioEndpointVolume ep = (IAudioEndpointVolume)epObj;

            bool muted;
            hr = ep.GetMute(out muted);
            if (hr != 0)
            {
              ErrorOnce("capture-getmute:" + id,
                        "ERROR capture-getmute endpoint=" + Text.Asc(id) + " hr=" + Audio.Hex(hr));
              continue;
            }

            if (trackedCapture.ContainsKey(id))
            {
              if (!muted)
              {
                Guid ctx = Guid.Empty;
                int mhr = ep.SetMute(true, ref ctx);
                if (Audio.SetMuteOk(mhr))
                  Out.Line("MUTED capture-again endpoint=" + Text.Asc(id));
                else
                  ErrorOnce("capture-remute:" + id,
                            "ERROR capture-remute endpoint=" + Text.Asc(id) + " hr=" + Audio.Hex(mhr));
              }
            }
            else if (ignoredCapture.Contains(id))
            {
              // Was already muted before we ever touched it; leave it alone.
            }
            else if (muted)
            {
              ignoredCapture.Add(id);
              Out.Line("INFO capture-already-muted endpoint=" + Text.Asc(id));
            }
            else
            {
              pending.Add(new PendingCapture(id, epObj, ep));
              keepForPending = true;
            }
          }
          finally
          {
            if (!keepForPending) Audio.Release(epObj);
            Audio.Release(dev);
          }
        }

        List<string> goneIgnored = new List<string>();
        foreach (string id in ignoredCapture) if (!seen.Contains(id)) goneIgnored.Add(id);
        foreach (string id in goneIgnored) ignoredCapture.Remove(id);
      }
      catch (Exception ex)
      {
        ErrorOnce("capture-scan-exception",
                  "ERROR capture-scan " + Text.Asc(ex.GetType().Name) + ": " + Text.Asc(ex.Message) + " (will retry)");
      }
      finally
      {
        Audio.Release(col);
      }

      if (pending.Count == 0) return;

      // Write-ahead again: record capture endpoints before muting them.
      for (int i = 0; i < pending.Count; i++) trackedCapture[pending[i].EndpointId] = pending[i].EndpointId;
      WriteStateSafe();
      bool anyFailed = false;
      for (int i = 0; i < pending.Count; i++)
      {
        PendingCapture p = pending[i];
        try
        {
          Guid ctx = Guid.Empty;
          int mhr = p.Volume.SetMute(true, ref ctx);
          if (Audio.SetMuteOk(mhr))
          {
            Out.Line("MUTED capture endpoint=" + Text.Asc(p.EndpointId));
          }
          else
          {
            anyFailed = true;
            trackedCapture.Remove(p.EndpointId);
            ErrorOnce("capture-mute:" + p.EndpointId,
                      "ERROR capture-mute endpoint=" + Text.Asc(p.EndpointId) + " hr=" + Audio.Hex(mhr));
          }
        }
        catch (Exception ex)
        {
          anyFailed = true;
          trackedCapture.Remove(p.EndpointId);
          ErrorOnce("capture-mute-ex:" + p.EndpointId,
                    "ERROR capture-mute endpoint=" + Text.Asc(p.EndpointId) + " "
                    + Text.Asc(ex.GetType().Name) + ": " + Text.Asc(ex.Message));
        }
        finally
        {
          Audio.Release(p.Root);
        }
      }
      if (anyFailed) WriteStateSafe();
    }
  }

  // ==========================================================================
  // Entry point / CLI
  // ==========================================================================

  internal static class Program
  {
    private static readonly string[] DefaultProcesses =
      new string[] { "Discord", "DiscordPTB", "DiscordCanary", "DiscordDevelopment" };

    private static int Main(string[] args)
    {
      try
      {
        return Run(args);
      }
      catch (Exception ex)
      {
        try
        {
          Out.Line("ERROR fatal " + Text.Asc(ex.GetType().Name) + ": " + Text.Asc(ex.Message));
        }
        catch (Exception)
        {
        }
        return 1;
      }
    }

    private static int Run(string[] args)
    {
      if (args == null || args.Length == 0)
      {
        return UsageError("no command");
      }
      string command = args[0].ToLowerInvariant();
      if (command == "--help" || command == "-h" || command == "/?" || command == "help")
      {
        WriteUsage();
        return 0;
      }
      if (command == "watch") return RunWatch(args);
      if (command == "recover") return RunRecover(args);
      return UsageError("unknown command: " + args[0]);
    }

    private static void WriteUsage()
    {
      Out.ErrorLine("SpellLearn Listening Helper");
      Out.ErrorLine("Usage:");
      Out.ErrorLine("  spelllearn-listening-helper.exe watch --state <file> [--poll-ms <ms>] [--processes <name[,name...]>]");
      Out.ErrorLine("  spelllearn-listening-helper.exe recover --state <file>");
      Out.ErrorLine("Defaults: --poll-ms 350, --processes Discord,DiscordPTB,DiscordCanary,DiscordDevelopment");
    }

    private static int UsageError(string message)
    {
      Out.ErrorLine("ERROR " + message);
      WriteUsage();
      return 2;
    }

    private static int RunWatch(string[] args)
    {
      string statePath = null;
      int pollMs = 350;
      string processesArg = null;
      int parsed;
      for (int i = 1; i < args.Length; i++)
      {
        string arg = args[i];
        string key = arg;
        string value = null;
        int eq = arg.IndexOf('=');
        if (arg.StartsWith("--", StringComparison.Ordinal) && eq > 2)
        {
          key = arg.Substring(0, eq);
          value = arg.Substring(eq + 1);
        }
        key = key.ToLowerInvariant();
        if (key == "--state")
        {
          if (value == null)
          {
            i++;
            if (i >= args.Length) return UsageError("missing value for --state");
            value = args[i];
          }
          statePath = value;
        }
        else if (key == "--poll-ms")
        {
          if (value == null)
          {
            i++;
            if (i >= args.Length) return UsageError("missing value for --poll-ms");
            value = args[i];
          }
          if (!int.TryParse(value, NumberStyles.Integer, CultureInfo.InvariantCulture, out parsed) || parsed < 10 || parsed > 600000)
            return UsageError("invalid --poll-ms (expected 10..600000): " + value);
          pollMs = parsed;
        }
        else if (key == "--processes")
        {
          if (value == null)
          {
            i++;
            if (i >= args.Length) return UsageError("missing value for --processes");
            value = args[i];
          }
          processesArg = value;
        }
        else
        {
          return UsageError("unknown option for watch: " + arg);
        }
      }
      if (string.IsNullOrEmpty(statePath)) return UsageError("--state <file> is required");
      statePath = Path.GetFullPath(statePath);

      List<string> processes = new List<string>();
      if (processesArg == null)
      {
        processes.AddRange(DefaultProcesses);
      }
      else
      {
        string[] parts = processesArg.Split(new char[] { ',', ';' }, StringSplitOptions.RemoveEmptyEntries);
        for (int i = 0; i < parts.Length; i++)
        {
          string p = parts[i].Trim();
          if (p.Length > 0) processes.Add(p);
        }
        if (processes.Count == 0) return UsageError("--processes must contain at least one process name");
      }

      ManualResetEvent releaseEvent = new ManualResetEvent(false);
      StartStdinReader(releaseEvent);

      Suppressor suppressor = new Suppressor(statePath, pollMs, processes, releaseEvent);

      try
      {
        Console.CancelKeyPress += delegate(object sender, ConsoleCancelEventArgs e)
        {
          e.Cancel = true;
          releaseEvent.Set();
        };
      }
      catch (Exception)
      {
      }

      return suppressor.Run();
    }

    private static int RunRecover(string[] args)
    {
      string statePath = null;
      for (int i = 1; i < args.Length; i++)
      {
        string arg = args[i];
        string key = arg;
        string value = null;
        int eq = arg.IndexOf('=');
        if (arg.StartsWith("--", StringComparison.Ordinal) && eq > 2)
        {
          key = arg.Substring(0, eq);
          value = arg.Substring(eq + 1);
        }
        key = key.ToLowerInvariant();
        if (key == "--state")
        {
          if (value == null)
          {
            i++;
            if (i >= args.Length) return UsageError("missing value for --state");
            value = args[i];
          }
          statePath = value;
        }
        else if (key == "--poll-ms" || key == "--processes")
        {
          // Tolerated for symmetry with watch; ignored by recover.
          if (value == null) i++;
        }
        else
        {
          return UsageError("unknown option for recover: " + arg);
        }
      }
      if (string.IsNullOrEmpty(statePath)) return UsageError("--state <file> is required");
      statePath = Path.GetFullPath(statePath);

      if (!File.Exists(statePath))
      {
        Out.Line("INFO recover nothing-to-do state=" + Text.Asc(statePath));
        return 0;
      }

      List<string> renderIds;
      List<string> captureIds;
      string readError;
      if (!StateFile.Read(statePath, out renderIds, out captureIds, out readError))
      {
        Out.Line("ERROR state-invalid path=" + Text.Asc(statePath) + " reason=" + Text.Asc(readError));
        return 1;
      }
      Out.Line("INFO recover found render=" + renderIds.Count + " capture=" + captureIds.Count
               + " state=" + Text.Asc(statePath));

      RestoreOutcome ro;
      IMMDeviceEnumerator enumerator = null;
      try
      {
        enumerator = (IMMDeviceEnumerator)new MMDeviceEnumeratorComObject();
        ro = RestoreEngine.RestoreRecords(enumerator, renderIds, captureIds);
      }
      catch (Exception ex)
      {
        ro = new RestoreOutcome();
        foreach (string id in renderIds) ro.FailedRender.Add(id);
        foreach (string id in captureIds) ro.FailedCapture.Add(id);
        Out.Line("ERROR recover " + Text.Asc(ex.GetType().Name) + ": " + Text.Asc(ex.Message));
      }
      finally
      {
        Audio.Release(enumerator);
      }

      if (ro.UnresolvedCount == 0)
      {
        if (!StateFile.Delete(statePath)) return 1;
        Out.Line("RESTORED render=" + ro.RenderRestored + " render-gone=" + ro.RenderGone
                 + " capture=" + ro.CaptureRestored + " capture-gone=" + ro.CaptureGone);
        return 0;
      }

      try
      {
        StateFile.WriteAtomic(statePath, StateFile.Build(ro.FailedRender, ro.FailedCapture));
      }
      catch (Exception ex)
      {
        Out.Line("ERROR state-write path=" + Text.Asc(statePath) + " " + Text.Asc(ex.Message));
      }
      Out.Line("ERROR restore-incomplete render=" + ro.FailedRender.Count
               + " capture=" + ro.FailedCapture.Count + " state=" + Text.Asc(statePath));
      return 1;
    }

    // ------------------------------------------------------------------------
    // stdin: a line "release" or EOF releases the watch; other lines are ignored.
    // Runs on a background thread; all failures simply signal release.
    // ------------------------------------------------------------------------

    private static void StartStdinReader(ManualResetEvent releaseEvent)
    {
      Thread thread = new Thread(delegate()
      {
        try
        {
          Stream stdin = Console.OpenStandardInput();
          byte[] buffer = new byte[256];
          StringBuilder line = new StringBuilder();
          while (true)
          {
            int n = stdin.Read(buffer, 0, buffer.Length);
            if (n <= 0)
            {
              // EOF: parent/Java/game closed the pipe or died.
              releaseEvent.Set();
              return;
            }
            for (int i = 0; i < n; i++)
            {
              byte b = buffer[i];
              if (b == (byte)'\n')
              {
                if (HandleStdinLine(line.ToString(), releaseEvent)) return;
                line.Length = 0;
              }
              else if (b != (byte)'\r')
              {
                if (line.Length < 4096) line.Append((char)b);
              }
            }
          }
        }
        catch (Exception)
        {
          releaseEvent.Set();
        }
      });
      thread.IsBackground = true;
      thread.Name = "stdin-reader";
      thread.Start();
    }

    private static bool HandleStdinLine(string line, ManualResetEvent releaseEvent)
    {
      if (line != null && string.Equals(line.Trim(), "release", StringComparison.OrdinalIgnoreCase))
      {
        releaseEvent.Set();
        return true;
      }
      return false;
    }
  }
}
