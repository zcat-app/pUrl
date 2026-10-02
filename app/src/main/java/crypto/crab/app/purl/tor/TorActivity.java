package crypto.crab.app.purl.tor;

import static crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale;
import static crypto.crab.app.purl.utils.RequestUtils.websiteVisitRequest;

import android.annotation.SuppressLint;
import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;

import org.torproject.jni.TorService;

import java.io.IOException;

import crypto.crab.app.purl.utils.SharedPreferencesUtils;

/**
 * Abstract activity with Tor connection management
 */
public abstract class TorActivity extends AppCompatActivity {
    protected static final boolean WITH_TOR = true;
    protected static final boolean WITHOUT_TOR = false;
    private final static boolean ENABLE_BACK_PRESS_EVENT = true;

    protected Context context;
    protected Context kokotcontext;
    protected boolean isTorEnabled;
    protected boolean isTorReady;

    private TorService torService;
    private ServiceConnection serviceConnection;

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        this.context = this;
        this.isTorEnabled = SharedPreferencesUtils.isAppUseTor(context);

        getOnBackPressedDispatcher().addCallback(
                new OnBackPressedCallback(ENABLE_BACK_PRESS_EVENT) {
                    @Override
                    public void handleOnBackPressed() {
                        onTorConnectionStop();
                        finish();
                    }
                }
        );

        if (isTorEnabled) {
            BroadcastReceiver broadcastReceiver = new BroadcastReceiver() {
                @Override
                public void onReceive(final Context context, final Intent intent) {
                    final String status = intent.getStringExtra(TorService.EXTRA_STATUS);
                    if (status != null) {
                        switch (status) {
                            case TorService.STATUS_ON:
                                onTorConnectionStartResult();
                                break;
                            case TorService.STATUS_OFF:
                                onTorConnectionStopResult();
                                break;
                            case TorService.STATUS_STARTING:
                            case TorService.STATUS_STOPPING:
                                onTorConnectionConnecting();
                                break;
                        }
                    }
                }
            };

            serviceConnection = new ServiceConnection() {
                @Override
                public void onServiceConnected(final ComponentName name, final IBinder service) {
                    //moved torService to a local variable, since we only need it once
                    torService = ((TorService.LocalBinder) service).getService();

                    while (torService.getTorControlConnection() == null) {
                        try {
                            Thread.sleep(500); //lame lame lame
                        } catch (InterruptedException e) {
                            e.printStackTrace();
                        }
                    }
                    try {
                        torService.getTorControlConnection().takeOwnership();
                    } catch (IOException e) {
                        onTorConnectionFailResult();
                    }
                    onTorConnectionStartResult();
                }

                @Override
                public void onServiceDisconnected(ComponentName name) {
                    //
                    onTorConnectionStopResult();
                }
            };


            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(broadcastReceiver, new IntentFilter(TorService.ACTION_STATUS), RECEIVER_NOT_EXPORTED);
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                registerReceiver(broadcastReceiver, new IntentFilter(TorService.ACTION_STATUS));
            }

            onTorConnectionStart();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (isTorReady) {
            onTorConnectionStartResult();
        }
        else {
            onTorConnectionStopResult();
        }
    }

    /**
     * Hook when Tor connection is established.
     */
    protected void onTorConnectionStartResult() {
        isTorReady = true;
        if (isTorEnabled) {
            restCalls(WITH_TOR);
        }
    }

    /**
     * Hook when Tor connection is in progress.
     */
    protected void onTorConnectionConnecting() {
        isTorReady = false;
    }

    /**
     * Hook when Tor connection is stopped.
     */
    protected void onTorConnectionStopResult() {
        isTorReady = false;
    }

    /**
     * Hook when the Tor connection failed to be established.
     */
    protected void onTorConnectionFailResult() {
        isTorReady = false;
    }

    /**
     *
     */
    protected void onTorConnectionStart() {
        if (isTorEnabled) {
            if (!isServiceRunning(getApplicationContext(), TorService.class)) {
                getApplicationContext().bindService(new Intent(getApplicationContext(), TorService.class), serviceConnection, BIND_AUTO_CREATE);
            }
            else {
                isTorReady = true;
            }
        }
    }

    protected void onTorConnectionStop() {
        if (isTorEnabled) {
//            torService.getTorControlConnection().shutdownTor(SIGNAL_SHUTDOWN);
//            unbindService(serviceConnection);
//            unregisterReceiver(broadcastReceiver);
        }
    }


    /**
     * To be overwritten if any HTTP requests should be send from the extending Activity.
     *
     * @param withTor
     */
    protected void restCalls(final boolean withTor) {
        //override
    };

    /**
     * Wrapper to check if Tor enabled by user if the Tor service is running and can be used to
     * send request over Tor network. If not, request is not send.
     *
     * If Tor is not enabled just send simple HTTP request.
     */
    protected void torProtectedRestCalls() {
        if (isTorEnabled) {
            if (isTorReady) {
                restCalls(WITH_TOR);
            }
        }
        else {
            restCalls(WITHOUT_TOR);
        }
    }

    // to enforce reloading of language after change
    @Override
    protected void attachBaseContext(final Context newBase) {
        kokotcontext = context;
        super.attachBaseContext(updateBaseContextLocale(newBase));
    }

    /**
     * Wrapper to that process sending the HTTP request with either WebActivity, or CustomTabs, if
     * Tor is not turned on.
     *
     * @param url
     */
    protected void visitLink(final String url) {
        websiteVisitRequest(context, url, isTorEnabled);
    }

    /**
     *
     *
     * @param context
     * @param serviceClass
     * @return
     */
    public static synchronized boolean isServiceRunning(final Context context, Class<?> serviceClass) {
        ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        if (manager != null) {
            for (ActivityManager.RunningServiceInfo service : manager.getRunningServices(Integer.MAX_VALUE)) {
                if (serviceClass.getName().equals(service.service.getClassName())) {
                    return true;
                }
            }
        }
        return false;
    }
}
