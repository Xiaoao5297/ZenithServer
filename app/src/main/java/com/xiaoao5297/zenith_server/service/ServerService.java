package com.xiaoao5297.zenith_server.service;

import android.app.*;
import android.content.*;
import android.os.*;

import androidx.core.app.NotificationCompat;

import com.xiaoao5297.zenith_server.R;

import com.xiaoao5297.zenith_server.activity.*;
import com.xiaoao5297.zenith_server.utils.*;

public class ServerService extends Service
{
	@Override
	@SuppressWarnings("ConstantConditions")
	public int onStartCommand(Intent intent,int flags,int startId)
	{
		String channelId = "running";
		if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
		{
			NotificationChannel channel=new NotificationChannel(channelId,"Server Running",NotificationManager.IMPORTANCE_LOW);
			channel.setDescription("Make sure the service won't die");
			getSystemService(NotificationManager.class).createNotificationChannel(channel);
		}
		startForeground(1,new NotificationCompat.Builder(getApplicationContext(), channelId).setOngoing(true)
			.setSmallIcon(R.drawable.ic_launcher)
			.setContentText(getString(R.string.message_tap_open))
			.setContentTitle((MainActivity.nukkitMode ? "Nukkit " : "PocketMine ") + getString(R.string.message_running))
			.setContentIntent(PendingIntent.getActivity(this,0,new Intent(getApplicationContext(),MainActivity.class),PendingIntent.FLAG_IMMUTABLE))
			.build());
		return START_NOT_STICKY;
	}
	
	@Override
	public void onDestroy()
	{
		if(!ServerUtils.isRestarting()) ServerUtils.killServer();
	}
	
	@Override
	public IBinder onBind(Intent intent)
	{
		return null;
	}
}
