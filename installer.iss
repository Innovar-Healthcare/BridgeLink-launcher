#define MyAppName "BridgeLink Administrator Launcher (OMSIC)"
#define MyAppVersion "1.3.1.8"
#define MyAppPublisher "OMSIC s.r.l."
#define MyAppExeName "BridgeLink-Launcher-OMSIC.exe"
#define AppId "{{7C9E2A41-3B5D-4F68-9A2C-EDP2662BRIDGELINK}}"

[Setup]
AppId={#AppId}
AppName={#MyAppName}
AppVersion={#MyAppVersion}
AppVerName={#MyAppName} {#MyAppVersion}
AppPublisher={#MyAppPublisher}
DefaultDirName={autopf}\BridgeLink-Launcher-OMSIC
DefaultGroupName=BridgeLink
DisableProgramGroupPage=yes
OutputDir=..\..\dist
OutputBaseFilename=BridgeLink-Launcher-OMSIC-1.3.1.8-setup
Compression=lzma2/ultra64
SolidCompression=yes
WizardStyle=modern
PrivilegesRequired=admin
ArchitecturesInstallIn64BitMode=x64
UninstallDisplayName={#MyAppName} {#MyAppVersion}
UninstallDisplayIcon={app}\{#MyAppExeName}
SetupIconFile=src\main\resources\images\bridgelink.ico

[Languages]
Name: "italian"; MessagesFile: "compiler:Languages\Italian.isl"
Name: "english"; MessagesFile: "compiler:Default.isl"

[Tasks]
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"; Flags: unchecked

[Files]
Source: "target\appimage\BridgeLink-Launcher-OMSIC\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs
Source: "lib\java-console.jar"; DestDir: "{app}\app\lib"; Flags: ignoreversion

[Icons]
Name: "{group}\BridgeLink Administrator Launcher"; Filename: "{app}\{#MyAppExeName}"; WorkingDir: "{app}"
Name: "{autodesktop}\BridgeLink Administrator Launcher"; Filename: "{app}\{#MyAppExeName}"; WorkingDir: "{app}"; Tasks: desktopicon

[Run]
Filename: "{app}\{#MyAppExeName}"; Description: "Avvia BridgeLink Administrator Launcher ora"; Flags: nowait postinstall skipifsilent

[Code]
function HasPreviousInstall(): Boolean;
var
  names: TArrayOfString;
  i: Integer;
  key: String;
begin
  Result := False;
  if RegGetSubkeyNames(HKLM, 'SOFTWARE\Microsoft\Windows\CurrentVersion\Uninstall', names) then
  begin
    for i := 0 to GetArrayLength(names) - 1 do
    begin
      key := names[i];
      if Pos(ExpandConstant('{#AppId}'), key) > 0 then
      begin
        Result := True;
        Exit;
      end;
    end;
  end;
  if RegGetSubkeyNames(HKCU, 'SOFTWARE\Microsoft\Windows\CurrentVersion\Uninstall', names) then
  begin
    for i := 0 to GetArrayLength(names) - 1 do
    begin
      key := names[i];
      if Pos(ExpandConstant('{#AppId}'), key) > 0 then
      begin
        Result := True;
        Exit;
      end;
    end;
  end;
end;

function InitializeSetup(): Boolean;
begin
  Result := True;
  if HasPreviousInstall() then
    MsgBox('Rilevata installazione precedente di ' + ExpandConstant('{#MyAppName}') + ' ' + ExpandConstant('{#MyAppVersion}') + '.' + #13#10 +
           'Procedo con l''aggiornamento automatico della versione esistente.', mbInformation, MB_OK);
end;
