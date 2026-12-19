// ============================================================================
// SpellLearn Listening Helper - test-only audio state tool (NOT shipped)
//
// Diagnostic utility used by test-listening-helper.ps1 to inspect and control
// Windows audio mute states independently of the helper under test.
//
// Commands:
//   list
//   snapshot <file>
//   restore-snapshot <file>
//   mute-session <pid> <true|false>
//   mute-capture <index|all|endpointId> <true|false>
//   closed-stdout-test <helper-exe> <state-file> <hold-ms>
//
// Built by the test script into %TEMP% (never into the repository); compiled
// with the same csc.exe /platform:x64 as the helper.
// ============================================================================

using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Globalization;
using System.IO;
using System.Runtime.InteropServices;
using System.Text;
using System.Threading;

namespace SpellLearnAudioTest
{
  internal enum EDataFlow { eRender = 0, eCapture = 1, eAll = 2 }
  internal enum ERole { eConsole = 0, eMultimedia = 1, eCommunications = 2 }

  [ComImport, Guid("BCDE0395-E52F-467C-8E3D-C4579291692E")]
  internal class MMDeviceEnumeratorComObject { }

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

  [ComImport, Guid("87CE5498-68D6-44E5-9215-6DA47EF883D8"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
  internal interface ISimpleAudioVolume
  {
    [PreserveSig] int SetMasterVolume(float fLevel, ref Guid eventContext);
    [PreserveSig] int GetMasterVolume(out float pfLevel);
    [PreserveSig] int SetMute([MarshalAs(UnmanagedType.Bool)] bool bMute, ref Guid eventContext);
    [PreserveSig] int GetMute([MarshalAs(UnmanagedType.Bool)] out bool pbMute);
  }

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

  internal sealed class SessionRow
  {
    public uint Pid;
    public string Proc;
    public int State;
    public bool Muted;
    public string EndpointId;
    public string InstanceId;
    public ISimpleAudioVolume Volume;
    public IAudioSessionControl Root;
  }

  internal sealed class CaptureRow
  {
    public int Index;
    public bool Muted;
    public string EndpointId;
    public IAudioEndpointVolume Volume;
    public object Root;
  }

  internal static class Tool
  {
    private const int DeviceActive = 1;
    private const uint ClsCtxAll = 23;
    private static readonly Guid IidSessionManager2 = new Guid("77AA99A0-1BD6-484F-8BC7-2C654C9A9B6F");
    private static readonly Guid IidEndpointVolume = new Guid("5CDF2C82-841E-4546-9722-0CF74078229A");
    private static readonly object Gate = new object();

    private static void Release(object o)
    {
      if (o == null) return;
      try { Marshal.FinalReleaseComObject(o); } catch (Exception) { }
    }

    private static void Print(string s) { Console.WriteLine(s); }

    // SetMute returns S_OK when changed and S_FALSE when the requested state
    // was already in effect; both are success.
    private static bool Ok(int hr) { return hr == 0 || hr == 1; }

    private static string ProcName(uint pid)
    {
      if (pid == 0) return "System";
      try
      {
        using (Process p = Process.GetProcessById((int)pid)) return p.ProcessName;
      }
      catch (Exception)
      {
        return "?";
      }
    }

    private static string ExeFromIid(string iid)
    {
      if (string.IsNullOrEmpty(iid)) return null;
      int bar = iid.IndexOf('|');
      if (bar < 0 || bar + 1 >= iid.Length) return null;
      string rest = iid.Substring(bar + 1);
      int pct = rest.IndexOf("%b", StringComparison.Ordinal);
      if (pct >= 0) rest = rest.Substring(0, pct);
      int slash = rest.LastIndexOfAny(new char[] { '\\', '/' });
      string file = slash >= 0 ? rest.Substring(slash + 1) : rest;
      if (file.EndsWith(".exe", StringComparison.OrdinalIgnoreCase)) file = file.Substring(0, file.Length - 4);
      if (file.Length == 0 || file[0] == '#' || file[0] == '@') return null;
      return file;
    }

    // Collects every render session on every active render endpoint.  The
    // returned rows hold their COM references; call ReleaseSessions when done.
    public static List<SessionRow> CollectSessions()
    {
      List<SessionRow> rows = new List<SessionRow>();
      IMMDeviceEnumerator enumerator = (IMMDeviceEnumerator)new MMDeviceEnumeratorComObject();
      IMMDeviceCollection col = null;
      try
      {
        IMMDeviceCollection c;
        int hr = enumerator.EnumAudioEndpoints(EDataFlow.eRender, DeviceActive, out c);
        if (hr != 0 || c == null) return rows;
        col = c;
        int n;
        if (col.GetCount(out n) != 0) return rows;
        for (int e = 0; e < n; e++)
        {
          IMMDevice dev = null;
          object mgrObj = null;
          IAudioSessionEnumerator sessions = null;
          try
          {
            if (col.Item(e, out dev) != 0 || dev == null) continue;
            string epId = null;
            dev.GetId(out epId);
            Guid iid = IidSessionManager2;
            if (dev.Activate(ref iid, ClsCtxAll, IntPtr.Zero, out mgrObj) != 0 || mgrObj == null) continue;
            IAudioSessionManager2 mgr = (IAudioSessionManager2)mgrObj;
            if (mgr.GetSessionEnumerator(out sessions) != 0 || sessions == null) continue;
            int sc;
            if (sessions.GetCount(out sc) != 0) continue;
            for (int i = 0; i < sc; i++)
            {
              IAudioSessionControl ctl = null;
              bool keep = false;
              try
              {
                if (sessions.GetSession(i, out ctl) != 0 || ctl == null) continue;
                IAudioSessionControl2 c2 = ctl as IAudioSessionControl2;
                ISimpleAudioVolume vol = ctl as ISimpleAudioVolume;
                if (c2 == null || vol == null) continue;
                uint pid = 0;
                int pidHr = c2.GetProcessId(out pid);
                if (pidHr == unchecked((int)0x0889000D)) pid = 0; // AUDCLNT_S_NO_SINGLE_PROCESS
                else if (pidHr != 0) continue;
                string iidS = null;
                c2.GetSessionInstanceIdentifier(out iidS);
                int state = 0;
                c2.GetState(out state);
                bool muted = false;
                vol.GetMute(out muted);
                SessionRow row = new SessionRow();
                row.Pid = pid;
                row.Proc = ProcName(pid);
                if (row.Proc == "?") row.Proc = ExeFromIid(iidS) ?? "?";
                row.State = state;
                row.Muted = muted;
                row.EndpointId = epId;
                row.InstanceId = iidS;
                row.Volume = vol;
                row.Root = ctl;
                rows.Add(row);
                keep = true;
              }
              finally
              {
                if (!keep) Release(ctl);
              }
            }
          }
          finally
          {
            Release(sessions);
            Release(mgrObj);
            Release(dev);
          }
        }
      }
      finally
      {
        Release(col);
        Release(enumerator);
      }
      return rows;
    }

    public static void ReleaseSessions(List<SessionRow> rows)
    {
      if (rows == null) return;
      for (int i = 0; i < rows.Count; i++) Release(rows[i].Root);
      rows.Clear();
    }

    public static List<CaptureRow> CollectCaptures()
    {
      List<CaptureRow> rows = new List<CaptureRow>();
      IMMDeviceEnumerator enumerator = (IMMDeviceEnumerator)new MMDeviceEnumeratorComObject();
      IMMDeviceCollection col = null;
      try
      {
        IMMDeviceCollection c;
        int hr = enumerator.EnumAudioEndpoints(EDataFlow.eCapture, DeviceActive, out c);
        if (hr != 0 || c == null) return rows;
        col = c;
        int n;
        if (col.GetCount(out n) != 0) return rows;
        for (int i = 0; i < n; i++)
        {
          IMMDevice dev = null;
          object epObj = null;
          bool keep = false;
          try
          {
            if (col.Item(i, out dev) != 0 || dev == null) continue;
            string id = null;
            dev.GetId(out id);
            Guid iid = IidEndpointVolume;
            if (dev.Activate(ref iid, ClsCtxAll, IntPtr.Zero, out epObj) != 0 || epObj == null) continue;
            IAudioEndpointVolume ep = (IAudioEndpointVolume)epObj;
            bool muted = false;
            ep.GetMute(out muted);
            CaptureRow row = new CaptureRow();
            row.Index = i;
            row.Muted = muted;
            row.EndpointId = id;
            row.Volume = ep;
            row.Root = epObj;
            rows.Add(row);
            keep = true;
          }
          finally
          {
            if (!keep) Release(epObj);
            Release(dev);
          }
        }
      }
      finally
      {
        Release(col);
        Release(enumerator);
      }
      return rows;
    }

    public static void ReleaseCaptures(List<CaptureRow> rows)
    {
      if (rows == null) return;
      for (int i = 0; i < rows.Count; i++) Release(rows[i].Root);
      rows.Clear();
    }

    public static string SafeText(string s)
    {
      if (s == null) return "";
      StringBuilder sb = new StringBuilder(s.Length);
      for (int i = 0; i < s.Length; i++)
      {
        char ch = s[i];
        if (ch >= 0x20 && ch <= 0x7E) sb.Append(ch); else sb.Append('?');
      }
      return sb.ToString();
    }

    public static string FormatState()
    {
      List<SessionRow> s = CollectSessions();
      List<CaptureRow> c = CollectCaptures();
      try
      {
        string javaw = "none";
        foreach (SessionRow r in s)
        {
          if (string.Equals(r.Proc, "javaw", StringComparison.OrdinalIgnoreCase))
          {
            if (javaw == "none") javaw = r.Muted ? "True" : "False";
            else if (!r.Muted) javaw = "False";
          }
        }
        StringBuilder caps = new StringBuilder();
        bool allMuted = c.Count > 0;
        for (int i = 0; i < c.Count; i++)
        {
          if (i > 0) caps.Append(",");
          caps.Append(c[i].Muted ? "True" : "False");
          if (!c[i].Muted) allMuted = false;
        }
        return "javawRenderMuted=" + javaw + " captureMuted=[" + caps.ToString() + "] allCapturesMuted=" + (allMuted ? "True" : "False");
      }
      finally
      {
        ReleaseSessions(s);
        ReleaseCaptures(c);
      }
    }

    private static bool IsJavawMuted()
    {
      List<SessionRow> s = CollectSessions();
      try
      {
        bool found = false;
        bool muted = true;
        foreach (SessionRow r in s)
        {
          if (!string.Equals(r.Proc, "javaw", StringComparison.OrdinalIgnoreCase)) continue;
          found = true;
          if (!r.Muted) muted = false;
        }
        return found && muted;
      }
      finally { ReleaseSessions(s); }
    }

    private static bool AllCapturesMuted()
    {
      List<CaptureRow> c = CollectCaptures();
      try
      {
        if (c.Count == 0) return false;
        for (int i = 0; i < c.Count; i++) if (!c[i].Muted) return false;
        return true;
      }
      finally { ReleaseCaptures(c); }
    }

    private static bool WaitUntil(Func<bool> condition, int timeoutMs)
    {
      Stopwatch sw = Stopwatch.StartNew();
      while (sw.ElapsedMilliseconds < timeoutMs)
      {
        try { if (condition()) return true; } catch (Exception) { }
        Thread.Sleep(100);
      }
      try { return condition(); } catch (Exception) { return false; }
    }

    // ------------------------------------------------------------------------

    private static int CmdList()
    {
      List<SessionRow> s = CollectSessions();
      List<CaptureRow> c = CollectCaptures();
      try
      {
        foreach (SessionRow r in s)
        {
          Print("RENDER pid=" + r.Pid + " proc=" + SafeText(r.Proc) + " state=" + r.State
                + " muted=" + r.Muted + " endpoint=" + SafeText(r.EndpointId)
                + " instance=" + SafeText(r.InstanceId));
        }
        foreach (CaptureRow r in c)
        {
          Print("CAPTURE index=" + r.Index + " muted=" + r.Muted + " endpoint=" + SafeText(r.EndpointId));
        }
      }
      finally
      {
        ReleaseSessions(s);
        ReleaseCaptures(c);
      }
      return 0;
    }

    private static int CmdSnapshot(string file)
    {
      List<SessionRow> s = CollectSessions();
      List<CaptureRow> c = CollectCaptures();
      try
      {
        StringBuilder sb = new StringBuilder();
        sb.Append("SPELLLEARN-TEST-SNAPSHOT v1\n");
        foreach (SessionRow r in s)
        {
          if (string.IsNullOrEmpty(r.InstanceId)) continue;
          sb.Append("render ").Append(Convert.ToBase64String(Encoding.UTF8.GetBytes(r.InstanceId)))
            .Append(' ').Append(r.Muted ? "True" : "False").Append('\n');
        }
        foreach (CaptureRow r in c)
        {
          if (string.IsNullOrEmpty(r.EndpointId)) continue;
          sb.Append("capture ").Append(Convert.ToBase64String(Encoding.UTF8.GetBytes(r.EndpointId)))
            .Append(' ').Append(r.Muted ? "True" : "False").Append('\n');
        }
        File.WriteAllText(file, sb.ToString(), Encoding.ASCII);
        Print("SNAPSHOT file=" + SafeText(file) + " render=" + s.Count + " capture=" + c.Count);
      }
      finally
      {
        ReleaseSessions(s);
        ReleaseCaptures(c);
      }
      return 0;
    }

    private static int CmdRestoreSnapshot(string file)
    {
      int renderSet = 0, captureSet = 0, missing = 0, failed = 0;
      if (!File.Exists(file)) { Print("RESTORED-SNAPSHOT missing-file=" + SafeText(file)); return 1; }
      string[] lines = File.ReadAllText(file, Encoding.UTF8).Split('\n');
      List<SessionRow> s = CollectSessions();
      List<CaptureRow> c = CollectCaptures();
      try
      {
        for (int li = 0; li < lines.Length; li++)
        {
          string line = lines[li].Trim();
          if (line.Length == 0 || line.StartsWith("SPELLLEARN-TEST-SNAPSHOT", StringComparison.Ordinal)) continue;
          string[] parts = line.Split(' ');
          if (parts.Length != 3) continue;
          string id = Encoding.UTF8.GetString(Convert.FromBase64String(parts[1]));
          bool value = string.Equals(parts[2], "True", StringComparison.OrdinalIgnoreCase);
          if (parts[0] == "render")
          {
            bool found = false;
            foreach (SessionRow r in s)
            {
              if (r.InstanceId != id) continue;
              found = true;
              Guid ctx = Guid.Empty;
              if (Ok(r.Volume.SetMute(value, ref ctx))) renderSet++; else failed++;
            }
            ReleaseSessions(s);
            s = CollectSessions();
            if (!found) missing++;
          }
          else if (parts[0] == "capture")
          {
            IMMDeviceEnumerator enumerator = (IMMDeviceEnumerator)new MMDeviceEnumeratorComObject();
            IMMDevice dev = null;
            object epObj = null;
            try
            {
              string valueText = parts[2];
              IMMDevice d;
              if (enumerator.GetDevice(id, out d) != 0 || d == null) { missing++; continue; }
              dev = d;
              Guid iid = IidEndpointVolume;
              if (dev.Activate(ref iid, ClsCtxAll, IntPtr.Zero, out epObj) != 0 || epObj == null) { failed++; continue; }
              IAudioEndpointVolume ep = (IAudioEndpointVolume)epObj;
              Guid ctx = Guid.Empty;
              int mhr = ep.SetMute(value, ref ctx);
              if (Ok(mhr)) captureSet++;
              else { failed++; Print("RESTORE-CAPTURE-FAIL-SETMUTE endpoint=" + SafeText(id) + " value=" + value + " hr=0x" + ((uint)mhr).ToString("X8")); }
            }
            catch (Exception ex)
            {
              failed++;
              Print("RESTORE-CAPTURE-EXCEPTION endpoint=" + SafeText(id) + " " + ex.GetType().Name + ": " + SafeText(ex.Message));
            }
            finally
            {
              Release(epObj);
              Release(dev);
              Release(enumerator);
            }
          }
        }
      }
      finally
      {
        ReleaseSessions(s);
        ReleaseCaptures(c);
      }
      Print("RESTORED-SNAPSHOT render=" + renderSet + " capture=" + captureSet + " missing=" + missing + " failed=" + failed);
      return (failed == 0) ? 0 : 1;
    }

    private static bool ParseBool(string s)
    {
      return string.Equals(s, "true", StringComparison.OrdinalIgnoreCase) || s == "1";
    }

    private static int CmdMuteSession(string pidText, string valueText)
    {
      uint pid = uint.Parse(pidText, CultureInfo.InvariantCulture);
      bool value = ParseBool(valueText);
      List<SessionRow> s = CollectSessions();
      int count = 0;
      int failed = 0;
      try
      {
        foreach (SessionRow r in s)
        {
          if (r.Pid != pid) continue;
          Guid ctx = Guid.Empty;
          if (Ok(r.Volume.SetMute(value, ref ctx))) count++; else failed++;
        }
      }
      finally { ReleaseSessions(s); }
      Print("MUTE-SESSION pid=" + pid + " value=" + value + " count=" + count + " failed=" + failed);
      return failed == 0 ? 0 : 1;
    }

    private static int CmdMuteCapture(string selector, string valueText)
    {
      bool value = ParseBool(valueText);
      List<CaptureRow> c = CollectCaptures();
      int count = 0;
      int failed = 0;
      try
      {
        for (int i = 0; i < c.Count; i++)
        {
          CaptureRow r = c[i];
          bool match;
          if (string.Equals(selector, "all", StringComparison.OrdinalIgnoreCase)) match = true;
          else if (string.Equals(selector, "none", StringComparison.OrdinalIgnoreCase)) match = false;
          else if (selector == r.Index.ToString(CultureInfo.InvariantCulture)) match = true;
          else match = string.Equals(selector, r.EndpointId, StringComparison.Ordinal);
          if (!match) continue;
          Guid ctx = Guid.Empty;
          if (Ok(r.Volume.SetMute(value, ref ctx))) count++; else failed++;
        }
      }
      finally { ReleaseCaptures(c); }
      Print("MUTE-CAPTURE selector=" + SafeText(selector) + " value=" + value + " count=" + count + " failed=" + failed);
      return failed == 0 ? 0 : 1;
    }

    private static int CmdClosedStdoutTest(string helperExe, string stateFile, string holdText)
    {
      int holdMs = int.Parse(holdText, CultureInfo.InvariantCulture);
      string args = "watch --state \"" + stateFile + "\" --processes javaw --poll-ms 100";
      ProcessStartInfo psi = new ProcessStartInfo(helperExe, args);
      psi.UseShellExecute = false;
      psi.CreateNoWindow = true;
      psi.RedirectStandardInput = true;
      psi.RedirectStandardOutput = true;
      psi.RedirectStandardError = true;

      Process p = Process.Start(psi);
      string firstLine = null;
      bool suppressed = false;
      bool exited = false;
      int exitCode = -999;
      string stderr = "";
      try
      {
        try { firstLine = p.StandardOutput.ReadLine(); } catch (Exception ex) { firstLine = "READ-ERR:" + ex.GetType().Name; }
        suppressed = WaitUntil(delegate() { return IsJavawMuted() && AllCapturesMuted(); }, 6000);
        try { p.StandardOutput.Close(); } catch (Exception) { }
        Thread.Sleep(holdMs);
        try { p.StandardInput.WriteLine("release"); p.StandardInput.Flush(); } catch (Exception) { }
        Thread.Sleep(150);
        try { p.StandardInput.Close(); } catch (Exception) { }
        exited = p.WaitForExit(10000);
        if (!exited) { try { p.Kill(); } catch (Exception) { } }
        else exitCode = p.ExitCode;
        try
        {
          string err = p.StandardError.ReadToEnd();
          stderr = SafeText(err).Replace("\r", " ").Replace("\n", " ");
        }
        catch (Exception) { }
      }
      finally
      {
        if (p != null && !p.HasExited) { try { p.Kill(); } catch (Exception) { } }
      }
      bool stateExists = File.Exists(stateFile);
      bool restored = WaitUntil(delegate() { return !IsJavawMuted() && !AllCapturesMuted(); }, 3000);
      Print("CLOSED-STDOUT-TEST first=" + SafeText(firstLine) + " suppressed=" + suppressed
            + " exited=" + exited + " exitCode=" + exitCode + " stateExists=" + stateExists
            + " restored=" + restored + " state={" + FormatState() + "} stderr=" + stderr);
      return 0;
    }

    private static int Main(string[] args)
    {
      lock (Gate)
      {
        try
        {
          if (args.Length == 0)
          {
            Print("usage: audio-test-tool list|snapshot|restore-snapshot|mute-session|mute-capture|closed-stdout-test ...");
            return 2;
          }
          string cmd = args[0].ToLowerInvariant();
          if (cmd == "list") return CmdList();
          if (cmd == "state") { Print("STATE " + FormatState()); return 0; }
          if (cmd == "snapshot" && args.Length >= 2) return CmdSnapshot(args[1]);
          if (cmd == "restore-snapshot" && args.Length >= 2) return CmdRestoreSnapshot(args[1]);
          if (cmd == "mute-session" && args.Length >= 3) return CmdMuteSession(args[1], args[2]);
          if (cmd == "mute-capture" && args.Length >= 3) return CmdMuteCapture(args[1], args[2]);
          if (cmd == "closed-stdout-test" && args.Length >= 4) return CmdClosedStdoutTest(args[1], args[2], args[3]);
          Print("unknown command or missing arguments");
          return 2;
        }
        catch (Exception ex)
        {
          Print("TOOL-ERROR " + ex.GetType().Name + ": " + SafeText(ex.Message));
          return 1;
        }
      }
    }
  }
}
