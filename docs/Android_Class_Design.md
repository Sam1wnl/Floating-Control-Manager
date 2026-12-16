# Floating Control Manager — クラス設計書

| 項目 | 内容 |
|---|---|
| 文書番号 | AND-DES-002 |
| 版数 | 1.1（パッケージ名確定） |
| 作成日 / 改訂日 | 2026-12-16 / 2026-12-16 |
| 対応仕様 | Android_Requirements.md / AND-REQ-001 v1.0 |
| 開発環境 | Android Studio / Java / XML / Android View |
| 対象 | minSdk 31 / compileSdk 36 / targetSdk 36 |
| 配置予定 | `docs/Android_Class_Design.md` |
| プロジェクト名 | FloatingControlManager |
| namespace / applicationId | `com.example.floatingcontrolmanager` |

### 改訂履歴

| 版 | 変更内容 |
|---|---|
| 1.0 | 初版（クラス設計、試験対応、コミット計画） |
| 1.1 | パッケージ名を確定し、構成・名称を修正。クラスの責務・機能要求は変更なし |

## 1. 設計方針

本アプリは、メイン画面からユーザーが開始した Foreground Service が、単一のフローティングウィンドウを OS の許可範囲内で管理する。Activity は画面表示と操作依頼に専念し、Activity が破棄されても Overlay は Service が所有する。

- Android Framework の理解を重視し、Java + XML と標準 API を中心に構築する。外部 Overlay ライブラリは使わない。
- Service・WindowManager・ジェスチャー・座標計算・永続化を分離する。状態変更の入口を絞り、相互の直接依存を避ける。
- UI と実行状態はメインスレッドに直列化する。位置計算などは Android View に依存しないテスト可能な部品とする。
- Overlay は一つのルート View を使い、展開・縮小で内容とサイズを変更する。状態ごとに Window を追加しない。
- 設定は SharedPreferences、実行中の状態は同一プロセス内のストアに保持する。Service の実行フラグを永続化しない。
- パッケージ名（基底パッケージ、namespace、applicationId）は `com.example.floatingcontrolmanager` に統一する。署名は配布時に確定する。

### 1.1 システム構成

```mermaid
flowchart TD
    MA[MainActivity] --> SC[OverlayServiceClient]
    SA[SettingsActivity] --> SR[SettingsRepository]
    MA --> PM[OverlayPermissionManager]
    SC --> FS[FloatingOverlayService]
    FS --> NS[NotificationHelper]
    FS --> PM
    FS --> OC[OverlayController]
    FS --> RS[RuntimeStateStore]
    MA --> RS
    SC --> RS
    OC --> VW[FloatingOverlayView]
    VW --> GC[GestureController]
    GC -->|操作イベント| OC
    OC --> SM[OverlayStateMachine]
    OC --> WM[OverlayWindowManager]
    WM --> SYS[Android WindowManager]
    OC --> DM[DisplayBoundsProvider]
    OC --> GE[GeometryCalculator]
    OC --> AN[SnapAnimator]
    OC --> SR
    FS --> SR
```

矢印は依存・通知方向の概略。実装では View と GestureController はコールバックを介して Controller に操作を通知し、Controller 自体に直接依存しない。

## 2. パッケージ構成

```text
app/src/main/
├── AndroidManifest.xml
├── java/com/example/floatingcontrolmanager/
│   ├── FloatingControlApplication.java
│   ├── ui/
│   │   ├── MainActivity.java
│   │   └── SettingsActivity.java
│   ├── service/
│   │   ├── FloatingOverlayService.java
│   │   ├── OverlayServiceClient.java
│   │   └── NotificationHelper.java
│   ├── permission/
│   │   └── OverlayPermissionManager.java
│   ├── overlay/
│   │   ├── OverlayController.java
│   │   ├── OverlayWindowManager.java
│   │   ├── FloatingOverlayView.java
│   │   ├── GestureController.java
│   │   ├── OverlayStateMachine.java
│   │   ├── DisplayBoundsProvider.java
│   │   ├── GeometryCalculator.java
│   │   ├── SnapAnimator.java
│   │   └── OverlayCallbacks.java
│   ├── data/
│   │   ├── SettingsRepository.java
│   │   └── RuntimeStateStore.java
│   ├── model/
│   │   ├── OverlaySettings.java
│   │   ├── OverlayGeometry.java
│   │   ├── AvailableBounds.java
│   │   ├── OverlayState.java
│   │   ├── InteractionState.java
│   │   ├── ServiceStatus.java
│   │   ├── RuntimeSnapshot.java
│   │   └── StopReason.java
│   └── util/
│       ├── DensityUtils.java
│       └── AppLogger.java
└── res/
    ├── layout/activity_main.xml
    ├── layout/activity_settings.xml
    ├── layout/view_floating_overlay.xml
    ├── layout/view_overlay_collapsed.xml
    ├── layout/view_overlay_expanded.xml
    ├── drawable/
    └── values/{strings.xml,dimens.xml,colors.xml,themes.xml}

app/src/test/java/         # ローカル JVM 単体試験
app/src/androidTest/java/  # Android 計装試験
```

## 3. クラス一覧・責務

### 3.1 主要クラス

| ID | クラス | 役割 | 主な対応要求 |
|---|---|---|---|
| CL-01 | `FloatingControlApplication` | 同一プロセス用の設定 Repository・実行状態 Store を生成し提供する | FR-26, NFR-04 |
| CL-02 | `MainActivity` | 権限・Service 状態表示、開始・停止、設定画面への遷移 | FR-18,20,22,23,26 |
| CL-03 | `SettingsActivity` | 吸着・透明度・全設定初期化の画面操作 | FR-27～30 |
| CL-04 | `FloatingOverlayService` | Foreground 化、Overlay の生成と終了、権限監視、通知と実行状態同期 | FR-14～26 |
| CL-05 | `OverlayServiceClient` | Activity から Service へ開始・停止要求を送信、連打制御 | FR-20,23,26 |
| CL-06 | `NotificationHelper` | 通知チャネル、継続通知、停止用 PendingIntent | FR-21,24 |
| CL-07 | `OverlayPermissionManager` | Overlay 許可判定、許可設定画面 Intent、取消監視 | FR-18,19 |
| CL-08 | `OverlayController` | Overlay 操作すべてを統括。表示状態、ドラッグ、リサイズ、保存、終了要求を調整 | FR-01～17,19,24,27～30 |
| CL-09 | `OverlayWindowManager` | Android WindowManager に対する唯一の直接操作窓口 | FR-09,14～17,19,24 |
| CL-10 | `FloatingOverlayView` | 縮小・展開・編集 UI、子 View の操作受付、操作回数表示 | FR-02,04,07,11,16,28,NFR-07 |
| CL-11 | `GestureController` | MotionEvent の解釈と操作の競合防止 | FR-01～08,11,13 |
| CL-12 | `OverlayStateMachine` | 表示状態と操作状態の合法な遷移を判定 | FR-01～04,06,13,16,23 |
| CL-13 | `DisplayBoundsProvider` | 利用可能画面領域の取得と回転・画面変更通知 | FR-09,11,12 |
| CL-14 | `GeometryCalculator` | 位置・サイズ制約、吸着位置、復元座標の純粋計算 | FR-03,08～12,27 |
| CL-15 | `SnapAnimator` | 端吸着アニメーションの開始・中断・終了 | FR-10,13,24 |
| CL-16 | `SettingsRepository` | SharedPreferences による設定保存、復元、初期化、変更通知 | FR-27～30 |
| CL-17 | `RuntimeStateStore` | Service の実行状態とエラーをメイン画面へ通知 | FR-19,23,25,26 |
| CL-18 | `DensityUtils` | dp/px の変換と丸め処理 | FR-09,11,12,27,NFR-08 |
| CL-19 | `AppLogger` | 起動・停止・エラー・状態遷移の統一ログ | NFR-06 |

### 3.2 モデル・インターフェース

| 名称 | 種別 | 内容 |
|---|---|---|
| `OverlaySettings` | immutable class | snapEnabled, opacityPercent, expandedWidthDp, expandedHeightDp, positionXDp, positionYDp（未保存を区別） |
| `OverlayGeometry` | immutable class | x, y, width, height（画面内の px） |
| `AvailableBounds` | immutable class | left, top, right, bottom（右・下は排他的 px） |
| `OverlayState` | enum | HIDDEN, COLLAPSED, EXPANDED, EDITING |
| `InteractionState` | enum | IDLE, PRESSING, DRAGGING, RESIZING, SNAPPING |
| `ServiceStatus` | enum | STOPPED, STARTING, RUNNING, STOPPING |
| `RuntimeSnapshot` | immutable class | status, overlayState, operationCount, sessionId, lastStopReason |
| `StopReason` | enum | USER_MAIN, USER_NOTIFICATION, USER_OVERLAY, PERMISSION_REVOKED, START_FAILED, WINDOW_FAILED, SYSTEM_DESTROYED |
| `OverlayCallbacks` | interface 群 | GestureListener、ViewListener、ControllerListener（UI 操作、状態変化、停止/エラー要求） |

値モデルは setter を持たず、変更時に新しいインスタンスを作る。`operationCount` は本設計では展開画面の操作領域ボタンへの有効な押下回数とし、Service セッション開始時に 0 に戻す（永続化しない）。

## 4. 詳細クラス設計

以下は主要フィールドと公開/主要メソッドの設計シグネチャ。コンストラクタは必要な依存とコールバックを受け取る。Android の override メソッドは実際の SDK シグネチャに従う。実装段階で補助メソッドは追加可能。

### CL-01 FloatingControlApplication extends Application
- 責務：Application Context を使う共有オブジェクトの初期化。Activity や Overlay View の参照を保持しない。
- フィールド：`SettingsRepository settingsRepository`, `RuntimeStateStore runtimeStateStore`。
- メソッド：`void onCreate()`, `SettingsRepository getSettingsRepository()`, `RuntimeStateStore getRuntimeStateStore()`。
- プロセス再生成時、RuntimeStateStore は必ず STOPPED から始める。

### CL-02 MainActivity extends AppCompatActivity
- フィールド：`OverlayServiceClient serviceClient`, `OverlayPermissionManager permissionManager`, `RuntimeStateStore runtimeStore`、状態ラベル・開始/停止ボタン。
- `void onCreate(Bundle)`：レイアウト設定、操作リスナー、ライフサイクル連動の状態購読を登録。
- `void onResume()`：Overlay 許可を再確認し、最新の実行状態を描画。許可画面から戻っただけでは勝手に Service を起動しない。
- `void onStartClicked()`：前面状態かつ許可済みなら開始要求、未許可なら OS の設定画面へ誘導。
- `void onStopClicked()`：停止要求。`void render(RuntimeSnapshot)`：最新状態で表示・ボタン有効状態を更新。
- `void openSettings()`：設定画面へ遷移。通知権限は API 33 以上でユーザーに説明・要求できるが、拒否で Overlay 起動は妨げない。
- Activity の `onDestroy()` では Service を停止しない。

### CL-03 SettingsActivity extends AppCompatActivity
- フィールド：`SettingsRepository repository`, Switch、SeekBar（50～100%）、初期化ボタン。
- `void onCreate(Bundle)`：既存値の読込と UI 設定。
- `void onSnapChanged(boolean)`, `void onOpacityChanged(int)`：Repository へ反映。プログラムによる UI 更新ではリスナーの再発火を抑える。
- `void onResetClicked()`：確認後、全設定を初期化。位置・サイズ・透明度・吸着を一括更新。
- Service 起動中は Repository の通知で反映される。Activity が Service や WindowManager を直接操作しない。

### CL-04 FloatingOverlayService extends Service
- フィールド：`OverlayController controller`, `NotificationHelper notificationHelper`, `OverlayPermissionManager permissionManager`, `RuntimeStateStore runtimeStore`, `SettingsRepository repository`, `long sessionId`, `boolean foregroundStarted`, `boolean terminating`。
- `void onCreate()`：依存初期化。まだ Window を追加しない。
- `int onStartCommand(Intent intent, int flags, int startId)`：ACTION_START/STOP の分岐。開始時、通知と Foreground 化を重い処理より先に済ませ、許可を再確認して Controller を生成・表示。成功したときだけ RUNNING。`START_NOT_STICKY` を返す。
- `IBinder onBind(Intent)`：非バインド方式なので null。
- `void handleStart(long requestId, int startId)`：開始済みなら再生成しない。開始エラーは終了へ。
- `void requestStop(StopReason reason)`：通知・メイン・閉じる操作・エラーを共通終了へ集約。
- `void terminate(StopReason reason)`：重複実行防止、状態 STOPPING、監視解除、Controller 解放、Foreground 通知削除、停止要求。例外時も後続解放を試みる。
- `void onConfigurationChanged(Configuration)`：Controller に領域再計算を依頼。
- `void onDestroy()`：共通のリソース解放を再呼出し可能にし、現在のセッションだけ STOPPED にする。
- Service は他プロセスへ公開しない。開始時は前面 Activity の明示操作限定。

### CL-05 OverlayServiceClient
- フィールド：`Context appContext`, `RuntimeStateStore runtimeStore`。
- `boolean startFromForeground(Activity activity)`：許可・Activity 前面・STOPPED を確認し STARTING を予約、明示 Intent で `startForegroundService`。要求 ID を付ける。送信失敗なら予約を解消してエラー表示。
- `boolean requestStop()`：RUNNING のときだけ STOPPING を予約し、明示した ACTION_STOP と sessionId を既存 Service に前面 Activity から送る。送信失敗時は実状態を維持して通知する。
- STARTING/STOPPING 中は開始・停止ボタンを無効化。Service でも重複・不正な要求を拒否する。

### CL-06 NotificationHelper
- フィールド：`NotificationManager manager`, チャネルID、通知ID。
- `void ensureChannel()`：低重要度の継続通知チャネルを作成。
- `Notification buildRunningNotification(long sessionId)`：アプリを開く操作、停止操作を含む通知を生成。停止 PendingIntent は明示 Intent、セッション識別子、`FLAG_IMMUTABLE` を使用。
- `void cancel()`：不要な通知を削除。通知拒否時も Service 自体の Foreground 化は必須とし、Main/Overlay に停止手段を残す。

### CL-07 OverlayPermissionManager
- フィールド：`Context context`, `AppOpsManager appOpsManager`, `OnOpChangedListener watcher`。
- `boolean isGranted()`：`Settings.canDrawOverlays(context)`。
- `Intent createPermissionSettingsIntent()`：`ACTION_MANAGE_OVERLAY_PERMISSION` を作成。端末が設定一覧を表示する場合を許容。
- `void startWatching(Runnable onRevoked)`：自分の SYSTEM_ALERT_WINDOW AppOp を監視し、通知をメインスレッドへ移し再確認する。
- `void stopWatching()`：監視停止、保留コールバック無効化。
- AppOps コールバックのみを信用しない。開始・画面復帰・Window 操作前および監視中の低頻度再確認（候補：1 秒）で補完し、許可を失ったら安全停止。

### CL-08 OverlayController
- フィールド：`OverlayWindowManager windowManager`, `FloatingOverlayView view`, `GestureController gesture`, `OverlayStateMachine stateMachine`, `DisplayBoundsProvider boundsProvider`, `GeometryCalculator calculator`, `SnapAnimator animator`, `SettingsRepository repository`, `OverlayGeometry geometry`, `OverlaySettings settings`, `int operationCount`, `boolean released`。
- `boolean show(OverlaySettings settings)`：縮小状態で位置を復元・補正し、一つの View を追加。監視とリスナーを登録。
- `void onSingleTap()`, `void onDoubleTap()`, `void onLongPress()`：状態遷移、位置のみ初期化、編集開始を実施。
- `void onDragStart(float rawX, float rawY)`, `void onDragMove(float rawX, float rawY)`, `void onDragEnd(boolean cancelled)`：開始時の位置と相対移動量で計算し、領域補正。正常終了かつ吸着有効なら吸着。CANCEL では吸着しない。
- `void onResizeStart(...)`, `void onResizeMove(...)`, `void onResizeEnd(boolean cancelled)`：編集状態のみサイズ変更を許可。
- `void onCollapseClicked()`, `void onEditDoneClicked()`, `void onCloseClicked()`, `void onOperationClicked()`：子 View からの通知を処理。閉じる操作は Service へ停止を依頼。
- `void onBoundsChanged(AvailableBounds)`, `void onSettingsChanged(OverlaySettings, ChangeKind)`：操作・アニメーションと競合させず画面を再計算。RESET は専用イベントとして処理。
- `void release()`：保留入力・座標更新・吸着を中断、位置サイズ保存、監視とリスナー解除、View を削除。冪等。失敗は理由付きで Service に通知。
- Controller が実行中の位置/サイズの唯一の書き手。WindowManager は計算や状態判断をしない。

### CL-09 OverlayWindowManager
- フィールド：Overlay 専用 Window Context、`WindowManager manager`, `View attachedView`, `WindowManager.LayoutParams params`, `boolean attached`。
- `void attach(View, OverlayGeometry, int opacityPercent)`：未追加時のみ addView。成功後に attached を確定。
- `void update(OverlayGeometry, int opacityPercent)`：追加済みの場合のみ LayoutParams を更新。設定値が変化しない場合は処理を省略。
- `void detach()`：自分が管理する View を removeView 系で削除。既に外れている場合も管理状態を整理。
- `boolean isAttached()`：内部管理状態と View の接続状態を適切に確認（add直後のレイアウト待ちと区別）。
- Window 操作の例外は握り潰さず Controller に伝える。add 失敗時は部分的な接続を確認、update 失敗時は共通停止。detach 失敗時はログと残存確認を行い、再試行可能な参照を成功前に捨てない。

### CL-10 FloatingOverlayView extends FrameLayout
- フィールド：縮小アイコン、展開パネル、ヘッダー、操作ボタン、縮小・閉じる・編集完了ボタン、サイズハンドル、回数ラベル、コールバック。
- `void render(OverlayState state, int operationCount)`：View 全体は差し替えない。表示内容と編集ハンドルの可視性だけ切り替える。
- `void bindListeners(OverlayCallbacks.ViewListener, GestureController)`：縮小アイコン/展開ヘッダーに移動・タップ用、サイズハンドルにリサイズ専用入力を割り当て、子ボタンの通常クリックは別ルートにする。
- `void clearListeners()`：停止時にリスナー解除。
- タップ操作は必要に応じ `performClick()` とアクセシビリティアクションで同じ意味の動作へ接続し、重複発火させない。色だけに頼らず説明を付け、ボタンは原則 48dp 以上。

### CL-11 GestureController implements View.OnTouchListener
- フィールド：`int activePointerId`, `float downRawX, downRawY`, `long downTime`, `int touchSlopPx`, `Handler mainHandler`, 単発タップ・長押し用 Runnable、入力世代番号、入力種別（MOVE/RESIZE）、マルチタッチ抑制フラグ。
- `boolean onTouch(View v, MotionEvent event)`：actionMasked で分岐し、操作イベントを通知する。開始から終端まで対象ジェスチャーを消費。
- `void handleDown(...)`, `void handleMove(...)`, `void handlePointerDown(...)`, `void handlePointerUp(...)`, `void handleUp(...)`, `void handleCancel()`：各入力を処理。
- `void cancelPending()`：遅延タップ・長押しを解除し、現在指を無効化。`void release()`：すべての保留処理とコールバックを解放。
- View の移動後も raw screen 座標で追跡。pointer index は毎回 ID から解決し、index が無効なら CANCEL 相当。
- タップの確定はダブルタップ待機時間経過後。長押し・ドラッグ・マルチタッチ・CANCEL で未確定イベントを取消す。

### CL-12 OverlayStateMachine
- フィールド：`OverlayState displayState`, `InteractionState interactionState`。
- `boolean showCollapsed()`, `boolean toggleExpanded()`, `boolean enterEditing()`, `boolean finishEditing()`, `boolean beginPress()`, `boolean beginDrag()`, `boolean beginResize()`, `boolean beginSnap()`, `void finishInteraction()`, `void hide()`。
- `OverlayState getDisplayState()`, `InteractionState getInteractionState()`。
- 違法遷移は false を返して何も変更しない。リサイズは EDITING のみ。HIDDEN では常に IDLE。Android UI や Service に依存させず単体試験可能にする。

### CL-13 DisplayBoundsProvider
- フィールド：Overlay Window Context、WindowManager、DisplayManager、領域変更リスナー、直前の領域。
- `AvailableBounds getAvailableBounds()`：WindowMetrics の bounds と WindowInsets（systemBars / displayCutout、原則 ignoringVisibility）から安全領域を求める。
- `void startWatching(Consumer<AvailableBounds>)`：DisplayListener を登録、WindowInsets 変化や Service の設定変更時にも再取得。
- `void refresh()`, `void stopWatching()`：再計算、監視解除。
- 同じ領域の連続通知をまとめる。縦横回転・密度変更時は操作を中断して現在位置とサイズを補正。初回 View 接続時に実際の Window 座標系との整合性も確認。

### CL-14 GeometryCalculator
- Android View/Service に依存しない、原則副作用なしの計算クラス。
- `OverlayGeometry defaultGeometry(AvailableBounds bounds, int sizePx, int marginPx)`：左上から 16dp 相当、縮小 56dp。
- `OverlayGeometry move(OverlayGeometry initial, float deltaX, float deltaY, AvailableBounds bounds)`：ドラッグと clamp。
- `OverlayGeometry resize(OverlayGeometry initial, float deltaX, float deltaY, AvailableBounds bounds, int minWidthPx, int minHeightPx)`：右下ハンドルでサイズ制約。
- `OverlayGeometry clamp(OverlayGeometry candidate, AvailableBounds bounds)`：領域からはみ出さないようサイズ・位置を補正。
- `OverlayGeometry nearestHorizontalEdge(OverlayGeometry current, AvailableBounds bounds)`：左右の端のうち近いほう（同距離なら左）を算出。
- `OverlayGeometry restore(OverlaySettings settings, OverlayState state, AvailableBounds bounds, float density)`：保存値を復元し clamp。状態はセッション開始時 COLLAPSED。

### CL-15 SnapAnimator
- フィールド：`ValueAnimator animator`, 実行世代番号。
- `void start(OverlayGeometry from, OverlayGeometry to, Consumer<OverlayGeometry> onFrame, Runnable onFinished)`：X の補間（仮：200ms、減速補間）、各フレームを Controller に渡す。
- `void cancel()`：途中位置のまま中断。旧アニメーションの終了コールバックは世代番号で無効化。
- `boolean isRunning()`, `void release()`：状態確認・Listener 解放。ここから WindowManager を直接呼ばない。

### CL-16 SettingsRepository
- フィールド：Application Context の `SharedPreferences prefs`、変更購読者。
- `OverlaySettings load()`：型・範囲を検証し、破損値には初期値を使用。
- `void saveGeometry(OverlayGeometry geometry, OverlayState displayState, AvailableBounds bounds, float density)`：領域相対位置を dp で保存。展開/編集時のみ展開サイズを更新。通常の縮小で展開サイズを上書きしない。
- `void setOpacity(int percent)`, `void setSnapEnabled(boolean enabled)`, `void resetPosition()`, `void resetAll()`：各設定を更新。全設定初期化は一つの Editor で書込み。
- `void addListener(...)`, `void removeListener(...)`：変更種別（GEOMETRY/PREFERENCES/RESET_POSITION/RESET_ALL）と新しい値を主スレッドで通知する。Controller 自身の保存は他の操作を再起動しない。
- MOVE フレームごとの保存は行わない。ドラッグ/リサイズ終了・吸着完了・正常停止・初期化で保存。`apply()` を用い、強制終了直前の未完了保存を保証しない。

### CL-17 RuntimeStateStore
- フィールド：`MutableLiveData<RuntimeSnapshot>`、現在の不変スナップショットと単調増加の request/session ID。
- `LiveData<RuntimeSnapshot> observeState()`, `RuntimeSnapshot current()`：Activity は lifecycle-aware に購読し最新値を受け取る。
- `long reserveStart()`：STOPPED のみ STARTING を予約する。
- `boolean reserveStop(long sessionId)`：該当する RUNNING セッションのみ STOPPING に予約。
- `void publishRunning(long sessionId, OverlayState state, int count)`, `void publishOverlayState(...)`, `void publishStopped(long sessionId, StopReason reason)`：Service からのみ実状態を更新。
- `void rollbackRejectedRequest(...)`：開始要求失敗なら STOPPED、停止送信失敗なら同じセッションの RUNNING に戻す（実状態を確認）。古い ID のイベントは無視する。
- Application 内のメモリ状態に限定し、プロセス終了時は初期化。Service は別プロセス化しない。

### CL-18 DensityUtils / CL-19 AppLogger
- `DensityUtils`：`int dpToPx(float dp, float density)`, `float pxToDp(int px, float density)`。変換は各表示領域の現在の density を用い、異常値を拒否。
- `AppLogger`：`void transition(String from, String to, long sessionId)`, `void info(String event)`, `void error(String event, Throwable cause)`。タグを統一し、他アプリ情報・個人情報・入力内容を出力しない。

## 5. UML クラス図

GitHub の Mermaid 対応 Markdown で参照する。補助モデルの詳細は 3.2 節参照。

```mermaid
classDiagram
    class FloatingControlApplication {
        +getSettingsRepository() SettingsRepository
        +getRuntimeStateStore() RuntimeStateStore
    }
    class MainActivity {
        +onResume()
        -onStartClicked()
        -onStopClicked()
        -render(snapshot)
    }
    class SettingsActivity {
        -onSnapChanged(enabled)
        -onOpacityChanged(percent)
        -onResetClicked()
    }
    class FloatingOverlayService {
        -sessionId : long
        +onStartCommand(intent, flags, startId) int
        +requestStop(reason)
        +onDestroy()
    }
    class OverlayServiceClient {
        +startFromForeground(activity) boolean
        +requestStop() boolean
    }
    class NotificationHelper {
        +ensureChannel()
        +buildRunningNotification(sessionId) Notification
    }
    class OverlayPermissionManager {
        +isGranted() boolean
        +startWatching(callback)
        +stopWatching()
    }
    class OverlayController {
        -geometry : OverlayGeometry
        -operationCount : int
        +show(settings) boolean
        +onDragMove(x, y)
        +onBoundsChanged(bounds)
        +release()
    }
    class FloatingOverlayView {
        +render(state, operationCount)
        +clearListeners()
    }
    class GestureController {
        -activePointerId : int
        +onTouch(view, event) boolean
        +cancelPending()
    }
    class OverlayStateMachine {
        -displayState : OverlayState
        -interactionState : InteractionState
        +toggleExpanded() boolean
        +enterEditing() boolean
        +beginDrag() boolean
        +hide()
    }
    class OverlayWindowManager {
        +attach(view, geometry, opacity)
        +update(geometry, opacity)
        +detach()
    }
    class DisplayBoundsProvider {
        +getAvailableBounds() AvailableBounds
        +startWatching(callback)
        +stopWatching()
    }
    class GeometryCalculator {
        +clamp(candidate, bounds) OverlayGeometry
        +move(initial, dx, dy, bounds) OverlayGeometry
        +nearestHorizontalEdge(current, bounds) OverlayGeometry
    }
    class SnapAnimator {
        +start(from, to, onFrame, onFinished)
        +cancel()
    }
    class SettingsRepository {
        +load() OverlaySettings
        +saveGeometry(geometry, state, bounds, density)
        +resetAll()
    }
    class RuntimeStateStore {
        +current() RuntimeSnapshot
        +observeState() LiveData
        +reserveStart() long
    }
    FloatingControlApplication "1" *-- "1" SettingsRepository
    FloatingControlApplication "1" *-- "1" RuntimeStateStore
    MainActivity --> OverlayServiceClient
    MainActivity --> OverlayPermissionManager
    MainActivity --> RuntimeStateStore
    SettingsActivity --> SettingsRepository
    OverlayServiceClient --> FloatingOverlayService : Intent
    OverlayServiceClient --> RuntimeStateStore
    FloatingOverlayService "1" *-- "0..1" OverlayController
    FloatingOverlayService --> NotificationHelper
    FloatingOverlayService --> OverlayPermissionManager
    FloatingOverlayService --> RuntimeStateStore
    OverlayController "1" *-- "1" FloatingOverlayView
    OverlayController "1" *-- "1" OverlayWindowManager
    OverlayController "1" *-- "1" GestureController
    OverlayController "1" *-- "1" OverlayStateMachine
    OverlayController --> DisplayBoundsProvider
    OverlayController --> GeometryCalculator
    OverlayController --> SnapAnimator
    OverlayController --> SettingsRepository
    FloatingOverlayView --> GestureController : listener
    OverlayWindowManager --> FloatingOverlayView : attach
```

所有を表す合成関係はオブジェクトの寿命を示す。共有 Repository/Store は Service や Activity から破棄しない。Service のセッション終了で Controller とその配下を破棄する。

## 6. 状態・操作設計

### 6.1 Service の状態

```mermaid
stateDiagram-v2
    [*] --> STOPPED
    STOPPED --> STARTING: 前面から開始要求・許可済
    STARTING --> RUNNING: foreground化とattach成功
    STARTING --> STOPPING: 開始失敗・許可取消
    RUNNING --> STOPPING: 停止要求・許可取消・致命的障害
    STOPPING --> STOPPED: 解放とService終了
    STARTING --> STOPPED: 開始要求送信失敗
    STOPPED --> STOPPED: 権限なし・案内
```

- STARTING は表示成功ではない。RUNNING は Foreground 化と addView が成功した状態。
- STOPPING 中の開始を拒否し、旧 Service の解放完了後にのみ次セッション開始を許可する。
- 解放が正常終了しない場合はエラーを明示する。残存 View を確認し、再起動で重複しないよう停止を完了するまで開始を許可しない。
- OS によるプロセス終了は lifecycle callback を保証しないため、メモリ状態は失われる設計。手動で再起動する。

### 6.2 表示状態

```mermaid
stateDiagram-v2
    [*] --> HIDDEN
    HIDDEN --> COLLAPSED: 表示開始
    COLLAPSED --> EXPANDED: シングルタップ
    EXPANDED --> COLLAPSED: シングルタップ・縮小
    COLLAPSED --> EDITING: 長押し
    EXPANDED --> EDITING: ヘッダー長押し
    EDITING --> EXPANDED: 編集完了
    COLLAPSED --> HIDDEN: 停止
    EXPANDED --> HIDDEN: 停止
    EDITING --> HIDDEN: 停止
```

ダブルタップは表示状態を維持したまま位置だけ初期化する。編集完了操作は専用ボタンとする。編集中はヘッダーの移動を許可するが、シングルタップで縮小しない。編集状態の縮小ボタンは非表示にし、完了操作後に使用可能とする。全設定初期化は本設計では仕様の初期状態 COLLAPSED に戻す。

### 6.3 入力の優先順位と遷移

| 入力/条件 | 処理 |
|---|---|
| 子操作ボタン | 子の click が優先。親のドラッグやジェスチャー判定に流さない |
| サイズハンドル | EDITING のみ、リサイズ専用。タップや長押しを発火しない |
| DOWN | ID・開始座標・開始 Window 位置を記録。吸着中ならその時点で中断 |
| MOVE（slop 未満） | PRESSING 維持。Window は動かさない |
| MOVE（slop 超過） | 未確定タップ・長押しを取消し DRAGGING/RESIZING。DOWN からの差分で計算 |
| 長押し成立 | slop 以内・単指・有効な領域なら編集遷移。残りの同一ストリームは消費し、次の DOWN まで別操作を開始しない |
| UP（単発候補） | ダブルタップ待機時間経過後、単発確定。2 度目の適合 DOWN/UP が成立すれば単発を抑制し位置リセットを1回だけ実行 |
| POINTER_DOWN | 追加指で再計算しない。未確定タップ・長押しを取消し、ドラッグ/リサイズ中のみ元の指を追跡し続ける |
| POINTER_UP（追跡指以外） | 元の指を追跡し続ける |
| POINTER_UP（追跡指） | CANCEL 相当で操作終了、残りの指へ引き継がない。次の新規 DOWN まで消費 |
| UP（ドラッグ/リサイズ） | 位置・サイズ確定。ドラッグ正常終了時かつ吸着ONの場合のみ吸着開始 |
| CANCEL | 遅延処理・押下状態・ID・操作状態をリセット。最後の有効位置を維持し、吸着しない |
| 画面変更・停止・全設定初期化 | 現在のジェスチャー・吸着を中断し、旧コールバックを無効化して再計算/解放 |

しきい値には ViewConfiguration の scaledTouchSlop、doubleTapTimeout、scaledDoubleTapSlop、longPressTimeout を使用する。ダブルタップは同じ操作領域で、時間・距離条件を満たす単指の二つのタップのみ。二度目がドラッグ等になった場合は保留した単発も破棄する設計とし、意図しない展開を防ぐ。吸着再操作時は、その瞬間に実際に表示されている位置をドラッグ開始位置とする。

## 7. 座標・WindowManager・永続化

### 7.1 座標計算

- モデル内の geometry / bounds は px の画面座標、設定は領域左上からの相対 dp。View 内 local 座標は移動計算に混ぜない。
- 画面領域の bounds に systemBars と displayCutout の安全 Insets を適用する。Insets の可視/不可視による位置の飛びを避けるため、原則として非表示時も考慮する。キーボードを取り込む用途はない。
- Window Context を TYPE_APPLICATION_OVERLAY 用に作り、同じ Context の WindowManager と WindowMetrics を使用する。
- gravity は TOP|LEFT（物理左上）を採用。WindowManager の配置原点と geometry の画面原点を変換する処理は CL-09 に集約する。Window が OS に再配置される可能性があるため、初回/画面変更時は実測の View 位置・サイズとの整合を検証し、Insets の二重加算を避ける。
- ドラッグの基本式：candidateX = startX + (rawX - downRawX)、Y も同様。
- clamp：幅 w = min(希望幅, 領域幅)、高さ h = min(希望高さ, 領域高さ)、x = max(left, min(candidateX, right - w))、y も同様。
- 領域が 0 以下の場合、更新を保留して再取得し、有効領域が戻らず表示不可なら安全停止。
- 縮小 56dp、展開初期 280×220dp、最小 200×160dp。狭い領域では領域サイズ優先。リサイズは右下ハンドルで行い、右端・下端までの制約を優先し、最小を満たす必要がある場合に左上位置を補正する。
- 回転等ではまずジェスチャー/アニメーションを取消し、現在の領域相対 dp 位置と希望展開サイズを新領域に復元・補正。狭い領域での一時的補正サイズだけでユーザーの希望展開サイズを上書きしない。
- Android 12〜16 の実機/エミュレータで Window origin を確認すること。端末の表示ポリシーによる調整は実機確認後に CL-09 内で修正する。

### 7.2 WindowManager.LayoutParams

| 項目 | 方針 |
|---|---|
| type | TYPE_APPLICATION_OVERLAY |
| flags | FLAG_NOT_FOCUSABLE / FLAG_NOT_TOUCH_MODAL（後者は明示）。全画面を覆わない |
| gravity | TOP と LEFT |
| format | PixelFormat.TRANSLUCENT |
| width / height | 計算済みの px サイズ |
| x / y | WindowManager 原点に変換した px |
| alpha | 0.5〜1.0。タップ対象の Overlay 自体は touchable のまま |
| View 数 | Service につき一つ |

Overlay の矩形外は通常の背後アプリが操作できるようにする。矩形内の透明部分を透過タッチとして扱う設計はしない。OS の untrusted touch 制限や保護画面での非表示は回避しない。

### 7.3 SharedPreferences 設計

| キー | 型 | 初期値 | 意味 |
|---|---|---|---|
| schema_version | int | 1 | 保存形式の版数 |
| has_position | boolean | false | 保存位置の有無 |
| position_x_dp | float | 16 | 領域左端からの距離 |
| position_y_dp | float | 16 | 領域上端からの距離 |
| expanded_width_dp | float | 280 | 希望する展開幅 |
| expanded_height_dp | float | 220 | 希望する展開高さ |
| opacity_percent | int | 100 | 50〜100% |
| snap_enabled | boolean | true | 左右吸着設定 |

Preference 名：floating_control_settings。表示状態・Service RUNNING フラグ・操作回数は保存しない。再起動時は縮小状態で、保存した位置および展開時サイズを使用する。設定初期化は位置・サイズ・透明度・吸着を一括更新。ダブルタップは位置だけを初期化する。

## 8. 主要シーケンス

### 8.1 開始処理

```mermaid
sequenceDiagram
    actor User
    participant A as MainActivity
    participant P as PermissionManager
    participant C as ServiceClient
    participant S as FloatingOverlayService
    participant N as NotificationHelper
    participant O as OverlayController
    participant W as OverlayWindowManager
    participant R as RuntimeStateStore
    User->>A: 開始
    A->>P: isGranted()
    alt 未許可
        A->>User: OSの許可画面へ案内
    else 許可済
        A->>C: startFromForeground()
        C->>R: STARTING予約
        C->>S: ACTION_START
        S->>N: 通知作成
        S->>S: startForeground()
        S->>P: 権限再確認
        S->>O: show(settings)
        O->>W: attach()
        alt 表示成功
            S->>R: RUNNING / COLLAPSED
            R-->>A: 状態通知
        else 権限・表示失敗
            S->>S: terminate(reason)
            S->>R: STOPPING → STOPPED
        end
    end
```

### 8.2 ドラッグと吸着

```mermaid
sequenceDiagram
    participant V as FloatingOverlayView
    participant G as GestureController
    participant C as OverlayController
    participant K as GeometryCalculator
    participant W as OverlayWindowManager
    participant A as SnapAnimator
    participant R as SettingsRepository
    V->>G: ACTION_DOWN
    G->>C: 押下・吸着取消
    V->>G: ACTION_MOVE（slop超過）
    G->>C: onDragStart / onDragMove
    C->>K: move + clamp
    C->>W: update()
    V->>G: ACTION_UP
    G->>C: onDragEnd(false)
    alt 吸着ON
        C->>K: nearestHorizontalEdge()
        C->>A: start()
        loop 吸着フレーム
            A-->>C: onFrame
            C->>W: update()
        end
    end
    C->>R: 最終位置保存
```

再 DOWN または取消で古い吸着コールバックを無効にし、終了イベントを多重実行しない。CANCEL は最後の有効位置だけ保存。

### 8.3 共通停止

```mermaid
sequenceDiagram
    participant Source as Main/通知/Overlay/権限監視
    participant S as FloatingOverlayService
    participant O as OverlayController
    participant W as OverlayWindowManager
    participant R as RuntimeStateStore
    Source->>S: 停止要求
    S->>R: STOPPING
    S->>S: 権限監視・保留要求解除
    S->>O: release()
    O->>O: 入力・アニメーション・設定/画面監視解除、保存
    O->>W: detach()
    S->>S: stopForeground(REMOVE)
    S->>S: stopSelf()
    S->>S: onDestroy() / 冪等解放
    S->>R: STOPPED
```

通常は STOPPED を解放終了後に公開。古い通知からの停止 Intent はセッション ID が異なれば無視し、稼働していない Service が STOP のみで生成された場合は Window を作らず終了する。

## 9. Android Manifest・権限方針

| 宣言 | 使用理由 |
|---|---|
| SYSTEM_ALERT_WINDOW | 他アプリ上の Overlay 表示（ユーザーの個別許可が必要） |
| FOREGROUND_SERVICE | Foreground Service の使用 |
| FOREGROUND_SERVICE_SPECIAL_USE | API 34 以降の specialUse タイプ |
| POST_NOTIFICATIONS | API 33 以降で通知欄に通知を表示するため |

Service は android:exported=false、android:foregroundServiceType=specialUse とする。用途説明として android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE を設定する（例：User-started persistent floating control panel with explicit stop controls）。API 34 以上では対応する type と権限を使用し、31〜33 では互換分岐を実施する。評価用 APK を前提とし、ストア審査通過を保証しない。Service の開始は Activity の前面から行い、Android 15 以降の例外・バックグラウンド起動制限を回避しない。不要な INTERNET、Accessibility Service、画面取得権限等は宣言しない。

## 10. 異常系・排他・性能

| ケース | 対応クラス | 処理 |
|---|---|---|
| 許可拒否/取消 | CL-07,04,08 | 表示しない、または共通停止。理由を RuntimeSnapshot に通知。ユーザー操作で再開始可能 |
| 起動失敗 | CL-05,04 | ForegroundServiceStartNotAllowedException / SecurityException 等を記録し開始状態を解消 |
| add/update 失敗 | CL-09,08,04 | BadTokenException、SecurityException、IllegalArgumentException 等を処理。途中接続確認、共通停止 |
| remove 失敗 | CL-09,04 | 既に削除済みか確認。必要に応じ一度安全に再試行し、残存/失敗を記録。成功と偽らない |
| 多重開始/停止 | CL-05,04,17 | Main Looper + 実行状態 + sessionId の三重防御。開始済み Service は再追加しない |
| 古い Listener/Animator | CL-11,13,15,08 | 世代番号と released を検査。停止・回転・再入力で古い callback を無効化 |
| 不正保存値 | CL-16,14 | 初期値・範囲補正。NaN、Infinity、型不正、過大サイズを拒否 |
| プロセス強制終了 | CL-01,04,16 | 自動再起動なし。再起動時にメモリ状態を初期化し保存値から復元 |
| 60Hz ドラッグ | CL-08,09,14 | 同一座標更新を省略、必要時は1フレームにつき最新座標1回に集約。終端イベントで最終値をフラッシュ。MOVE中はI/Oしない |

例外は責務境界（Service起動、権限、Window更新、永続化）で処理し、Throwable の無条件握り潰しは行わない。異常停止でも解放を各段階で試み、ログに失敗した工程を残す。アニメーション、設定変更、権限監視は主スレッドへディスパッチし、同じスレッドで状態と View を更新する。圧縮・保存・ログ等のコストでドラッグを止めない。

## 11. 要求トレーサビリティ

### 機能要求

| 要求 | 実装担当 | 試験 |
|---|---|---|
| FR-01 | CL-11,12,08 | TC-02,03 |
| FR-02 | CL-11,12,10,08 | TC-02 |
| FR-03 | CL-11,08,14,16 | TC-02,10 |
| FR-04 | CL-11,12,10,08 | TC-02 |
| FR-05 | CL-11 | TC-02 |
| FR-06 | CL-11,08 | TC-03 |
| FR-07 | CL-10,11 | TC-03 |
| FR-08 | CL-11,08,14,09 | TC-04 |
| FR-09 | CL-13,14,09 | TC-04,05 |
| FR-10 | CL-08,14,15 | TC-04 |
| FR-11 | CL-10,11,12,14,08 | TC-05 |
| FR-12 | CL-13,08,14,18 | TC-05 |
| FR-13 | CL-08,11,15 | TC-04 |
| FR-14 | CL-04,09 | TC-06 |
| FR-15 | CL-09,08 | TC-07 |
| FR-16 | CL-08,10,12,09 | TC-07 |
| FR-17 | CL-09 | TC-06,12 |
| FR-18 | CL-02,07,05 | TC-01 |
| FR-19 | CL-07,09,08,04 | TC-01,08,13 |
| FR-20 | CL-02,05,04 | TC-08,12 |
| FR-21 | CL-06,04 | TC-08 |
| FR-22 | CL-02,04 | TC-06 |
| FR-23 | CL-04,05,17 | TC-07 |
| FR-24 | CL-04,08,09,11,13,15,16 | TC-07,08,11 |
| FR-25 | CL-01,04,17 | TC-09 |
| FR-26 | CL-02,04,17 | TC-06 |
| FR-27 | CL-16,14,18,08 | TC-09,10 |
| FR-28 | CL-03,16,08,09 | TC-10 |
| FR-29 | CL-03,16,08,15 | TC-10 |
| FR-30 | CL-03,16,08,14 | TC-10 |

### 非機能要求

| 要求 | 実装方針/対象 | 試験 |
|---|---|---|
| NFR-01 | 冪等操作、100回繰返し | TC-07 |
| NFR-02 | ドラッグ時のフレーム更新制限、保存抑制 | TC-11（p95 33.3ms以内を目標） |
| NFR-03 | View、Animator、Listenerの解放 | TC-07,08,11 |
| NFR-04 | 責務分割、依存関係レビュー | TC-14 |
| NFR-05 | 権限最小化、保護画面尊重 | TC-12 |
| NFR-06 | CL-19 と統一イベントログ | TC-15 |
| NFR-07 | CL-10およびActivityのUI | TC-16 |
| NFR-08 | API 31/33/34/35/36で主要試験 | TC-12 |

追加試験 ID（設計時案）：TC-13 Window 操作失敗注入・開始失敗、TC-14 設計/コード責務レビュー、TC-15 実行ログ確認、TC-16 アクセシビリティと48dp領域確認。既存 TC-01〜12 の内容は要求仕様書に従い、実装後に別途試験仕様書へ詳細な前提条件・手順・期待値を記載する。

## 12. GitHub 開発・コミット計画

今回の設計書は最初のコミット候補。以降は機能ごとに実装し、対応試験を同じコミットに含める。巨大な一括コミットにしない。各コミットが可能な限り独立してビルドできる状態を守る。

| No. | 予定 | コミットメッセージ案 | 実装・確認内容 |
|---|---|---|---|
| 01 | Day 1 | docs: add requirements and class design | 要求定義書、クラス図、責務・試験マッピング |
| 02 | Day 2 | chore: initialize Android Java project | Gradle Wrapper、Java/XML、API設定、.gitignore、初回ビルド |
| 03 | Day 2 | feat: add overlay permission flow | CL-02,07、許可確認、OS設定画面、TC-01 |
| 04 | Day 2 | feat: implement foreground service lifecycle | CL-01,04,05,06,17、通知、開始停止、TC-08の基本 |
| 05 | Day 3 | feat: implement single overlay window | CL-08,09,10の最小構成、add/update/remove、単一表示 |
| 06 | Day 4 | feat: distinguish tap and long press gestures | CL-11,12の基本、単発/二重/長押し、TC-02識別試験 |
| 07 | Day 4 | feat: handle multitouch and cancel events | 追跡指・子View・CANCEL、TC-03 |
| 08 | Day 5 | feat: implement bounded overlay dragging | CL-13,14,18、相対座標/clamp、TC-04基本 |
| 09 | Day 5 | feat: implement edge snapping and interruption | CL-15、端吸着、再操作取消、TC-04完了 |
| 10 | Day 6 | feat: implement expanded and edit modes | CL-10,12の展開縮小・編集・操作回数、TC-07表示切替 |
| 11 | Day 6 | feat: implement overlay resizing | 編集ハンドル、サイズ制限、TC-05サイズ |
| 12 | Day 7 | feat: handle display changes | 回転、密度、Insets更新、TC-05完了 |
| 13 | Day 7 | feat: persist geometry and overlay settings | CL-03,16、保存復元・透明度・吸着・初期化、TC-09,10 |
| 14 | Day 8 | fix: handle revoked permissions and window failures | 監視、失敗注入、起動・更新失敗、TC-01,08,13 |
| 15 | Day 8 | fix: finalize service cleanup and state synchronization | 多重操作、解放、古いセッション排除、TC-06,07 |
| 16 | Day 9 | test: add compatibility and performance coverage | TC-11,12,14〜16、試験結果と証跡 |
| 17 | Day 10 | fix: resolve regression findings | 不具合単位に分割（必要な回数） |
| 18 | Day 10 | docs: add release and evaluation documentation | 操作手順、既知制約、APKの配布手順、試験結果、タグ v1.0.0 候補 |

No.06 はジェスチャー通知と状態判定のテストを先行し、No.10 で本 UI に接続する。途中段階では後続機能未実装を README に明記する。コミット日時・ハッシュ・合否は実作業で記録し、この表の予定を実績として扱わない。

推奨ブランチ：main（動作確認済み）、feature/overlay-permission、feature/service-lifecycle 等の機能ブランチ。feature を main に統合する際に機能単位の履歴が残るようにする。コミットフォーマットは Conventional Commits ベース（feat/fix/test/docs/chore）。

コミット前の確認例（Windows PowerShell）：

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
git status
git diff --check
git add <変更対象ファイル>
git diff --cached
git commit -m "feat: implement single overlay window"
```

計装試験は対象エミュレータ/実機が起動した状態で .\gradlew.bat :app:connectedDebugAndroidTest。署名鍵、local.properties、個人の SDK パス、ビルド生成物、実機ログの個人情報はコミットしない。評価 APK は最終的に GitHub Releases 等で別途配布する案とする。

## 13. 設計上の未確定事項と確認事項

| 項目 | 本設計での仮定・確認内容 |
|---|---|
| 操作回数 | 展開画面の専用操作ボタンを1回押すごとに加算。セッション中のみ保持 |
| Settings画面 | 透明度は即時反映、吸着は次回ドラッグから反映。吸着OFF変更時に現在の吸着は中断。全設定初期化で縮小状態へ戻る |
| 編集状態 | ヘッダー移動可、編集完了は専用ボタン、編集中の単発タップによる縮小なし |
| 座標系 | WindowMetrics/Insetsと実際のWindow配置の差はAPI31〜36で検証。端末差をCL-09とCL-13に閉じ込める |
| アニメーション | 200msを初期値。操作性・性能試験結果で調整 |
| 権限監視 | AppOps + 低頻度再確認を採用。監視のタイミングと端末差は実機テストで検証 |
| Foreground Service | specialUse を評価用アプリの候補として採用。API別の起動・停止確認を初期コミットで実施 |
| GitHub | リポジトリ共有・作成・push は未実行。本設計書の合意後、ユーザー指定のリポジトリにて開始 |
| 試験 | 本書は設計案であり、実装・ビルド・端末動作試験・性能測定は未実施 |

## 14. 参考資料（Android Developers）

- [Foreground Service のバックグラウンド起動制限](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start)
- [ServiceInfo — FOREGROUND_SERVICE_TYPE_SPECIAL_USE](https://developer.android.com/reference/android/content/pm/ServiceInfo#FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
- [Android 15 の Foreground Service 変更](https://developer.android.com/about/versions/15/changes/foreground-service-types)
- [Settings.canDrawOverlays](https://developer.android.com/reference/android/provider/Settings#canDrawOverlays(android.content.Context))
- [AppOpsManager](https://developer.android.com/reference/android/app/AppOpsManager)
- [WindowManager.LayoutParams](https://developer.android.com/reference/android/view/WindowManager.LayoutParams)
- [WindowMetrics](https://developer.android.com/reference/android/view/WindowMetrics)
- [MotionEvent](https://developer.android.com/reference/android/view/MotionEvent)
- [ViewConfiguration](https://developer.android.com/reference/android/view/ViewConfiguration)

以上。
