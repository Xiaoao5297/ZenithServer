package com.xiaoao5297.zenith_server.activity;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.*;
import android.os.*;
import android.provider.Settings;
import android.util.Log;
import android.view.*;
import android.widget.*;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.viewpager2.adapter.FragmentStateAdapter;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.navigation.NavigationBarView;

import com.xiaoao5297.zenith_server.R;

import org.json.*;

import java.io.*;
import java.net.*;
import java.nio.charset.*;

import com.xiaoao5297.zenith_server.exception.*;
import com.xiaoao5297.zenith_server.fragment.ConsoleFragment;
import com.xiaoao5297.zenith_server.fragment.MainFragment;
import com.xiaoao5297.zenith_server.fragment.ServerAssistantFragment;
import com.xiaoao5297.zenith_server.fragment.SettingsFragment;
import com.xiaoao5297.zenith_server.service.*;
import com.xiaoao5297.zenith_server.utils.*;

@SuppressWarnings({"ResultOfMethodCallIgnored","UnusedReturnValue"})
public class MainActivity extends AppCompatActivity implements Handler.Callback
{
	public final static int ACTION_STOP_SERVICE=1, ACTION_START_FAILED_WARNING=2,
		ACTION_SERVER_STATE_CHANGED=3, ACTION_SERVER_START_PHASE=4;

	public final static int CHOOSE_PHP_CODE=1, CHOOSE_JAVA_CODE=2;

	public final static int REQUEST_STORAGE = 0;

	public static Intent serverIntent=null;
	public static Handler actionHandler=null;
	public static JSONObject urls_json=null;
	public static JSONObject phpInfoJson=null;

	public static boolean nukkitMode=false, ansiMode=false;

	public static void postMessage(int arg1,int arg2,Object obj)
	{
		if(actionHandler!=null)
		{
			Message msg=new Message();
			msg.arg1=arg1;
			msg.arg2=arg2;
			msg.obj=obj;
			actionHandler.sendMessage(msg);
		}
	}

	public static void postStopService()
	{
		postMessage(ACTION_STOP_SERVICE,0,null);
	}

	public static void postStartFailedWarning()
	{
		postMessage(ACTION_START_FAILED_WARNING,0,null);
	}

	private ViewPager2 viewPager;
	private TabPagerAdapter pagerAdapter;
	private boolean isNavUpdating=false;

	@Override
	public void onCreate(Bundle savedInstanceState)
	{
		AppCompatDelegate.setCompatVectorFromResourcesEnabled(true);
		super.onCreate(savedInstanceState);
		setContentView(R.layout.activity_main);

		ConfigProvider.init(getSharedPreferences("config",0));

		if(ConfigProvider.getBoolean("FirstRun",true))
		{
			showReadmeDialog();
		}

		ansiMode=ConfigProvider.getBoolean("ANSIMode",true);
		nukkitMode=ConfigProvider.getBoolean("NukkitMode",nukkitMode);

		ServerUtils.init(this);
		try
		{
			ServerUtils.installBusybox(this);
		}
		catch(ABINotSupportedException e)
		{
			alertABIWarning(e.binaryName,null);
		}
		catch(Exception e)
		{
			toast(e.getMessage());
		}

		viewPager=findViewById(R.id.view_pager);
		pagerAdapter=new TabPagerAdapter(this);
		viewPager.setAdapter(pagerAdapter);
		viewPager.setOffscreenPageLimit(3);
		viewPager.setUserInputEnabled(false);

		reloadUrls();
		loadPhpInfo();

		actionHandler=new Handler(this);
		serverIntent=new Intent(this,ServerService.class);

		BottomNavigationView bottomNav=findViewById(R.id.bottom_nav);
		viewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback()
		{
			@Override
			public void onPageSelected(int position)
			{
				if(isNavUpdating) return;
				isNavUpdating=true;
				int[] ids={R.id.nav_home,R.id.nav_console,R.id.nav_settings,R.id.nav_assistant};
				bottomNav.setSelectedItemId(ids[position]);
				int[] titles={R.string.activity_main,R.string.activity_console,R.string.activity_settings,R.string.activity_main};
				setTitle(titles[position]);
				invalidateOptionsMenu();
				isNavUpdating=false;
			}
		});
		bottomNav.setOnItemSelectedListener(new NavigationBarView.OnItemSelectedListener()
		{
			@Override
			public boolean onNavigationItemSelected(@NonNull MenuItem item)
			{
				if(isNavUpdating) return true;
				isNavUpdating=true;
				int id=item.getItemId();
				int pos=id==R.id.nav_home?0:id==R.id.nav_console?1:id==R.id.nav_settings?2:id==R.id.nav_assistant?3:3;
				viewPager.setCurrentItem(pos,true);
				invalidateOptionsMenu();
				int[] titles={R.string.activity_main,R.string.activity_console,R.string.activity_settings,R.string.activity_main};
				setTitle(titles[pos]);
				isNavUpdating=false;
				return true;
			}
		});

		checkStoragePermission();
	}

	private void checkStoragePermission()
	{
		if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.R)
		{
			if(!Environment.isExternalStorageManager())
			{
				AlertDialog dialog=new AlertDialog.Builder(this)
					.setTitle(R.string.dialog_storage_permission_title)
					.setMessage(R.string.dialog_storage_permission_message)
					.setCancelable(false)
					.setPositiveButton(R.string.button_ok,new DialogInterface.OnClickListener()
					{
						@Override
						public void onClick(DialogInterface dialog,int which)
						{
							Intent intent=new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
							intent.setData(Uri.parse("package:"+getPackageName()));
							startActivityForResult(intent,REQUEST_STORAGE);
						}
					})
					.setNegativeButton(R.string.dialog_readme_exit,new DialogInterface.OnClickListener()
					{
						@Override
						public void onClick(DialogInterface dialog,int which)
						{
							finish();
						}
					})
					.create();
				dialog.show();
			}
		}
		else
		{
			if(ContextCompat.checkSelfPermission(this,Manifest.permission.WRITE_EXTERNAL_STORAGE)!=PackageManager.PERMISSION_GRANTED)
			{
				ActivityCompat.requestPermissions(this,new String[]{
					Manifest.permission.WRITE_EXTERNAL_STORAGE
				},REQUEST_STORAGE);
			}
		}
	}

	private void loadPhpInfo()
	{
		try
		{
			InputStream is=getAssets().open("php/phpInfo.json");
			ByteArrayOutputStream baos=new ByteArrayOutputStream();
			byte[] buf=new byte[4096];int n;
			while((n=is.read(buf))!=-1) baos.write(buf,0,n);
			is.close();
			phpInfoJson=new JSONObject(new String(baos.toByteArray(),StandardCharsets.UTF_8));
		}
		catch(Exception e)
		{
			phpInfoJson=null;
		}
	}

	@Override
	public void onRequestPermissionsResult(int requestCode,@NonNull String[] permissions,@NonNull int[] grantResults)
	{
		if(requestCode==REQUEST_STORAGE)
		{
			if(grantResults.length==0 || grantResults[0]!=PackageManager.PERMISSION_GRANTED)
			{
				new AlertDialog.Builder(this)
					.setTitle(R.string.dialog_storage_permission_title)
					.setMessage(R.string.dialog_storage_permission_message)
					.setCancelable(false)
					.setPositiveButton(R.string.button_ok,new DialogInterface.OnClickListener()
					{
						@Override
						public void onClick(DialogInterface dialog,int which)
						{
							checkStoragePermission();
						}
					})
					.setNegativeButton(R.string.dialog_readme_exit,new DialogInterface.OnClickListener()
					{
						@Override
						public void onClick(DialogInterface dialog,int which)
						{
							finish();
						}
					})
					.create()
					.show();
			}
		}
	}

	@Override
	protected void onActivityResult(int requestCode,int resultCode,Intent data)
	{
		if(requestCode==REQUEST_STORAGE)
		{
			if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.R)
			{
				if(!Environment.isExternalStorageManager())
				{
					finish();
				}
			}
			return;
		}
		if(requestCode==100)
		{
			if(resultCode==RESULT_OK && data!=null)
			{
				final Uri uri=data.getData();
				new Thread(new Runnable()
				{
					public void run()
					{
						try
						{
							OutputStream os=getContentResolver().openOutputStream(uri);
							os.write(ConsoleFragment.getLogText().getBytes(StandardCharsets.UTF_8));
							os.close();
							runOnUiThread(new Runnable()
							{
								public void run()
								{
									toast("导出成功");
								}
							});
						}
						catch(Exception e)
						{
							runOnUiThread(new Runnable()
							{
								public void run()
								{
									toast("导出失败: "+e.getMessage());
								}
							});
						}
					}
				}).start();
			}
			return;
		}
		if(data==null)
		{
			return;
		}
		final Uri choose=data.getData();
		final ProgressDialog processing_dialog=new ProgressDialog(this);
		processing_dialog.setCancelable(false);
		processing_dialog.setMessage(getString(R.string.message_installing));
		processing_dialog.show();
		switch(requestCode)
		{
		case CHOOSE_PHP_CODE:
			new Thread(new Runnable()
			{
				public void run()
				{
					try
					{
						File inside=new File(ServerUtils.getAppDirectory(),"php");
						inside.delete();
						ServerUtils.copyStream(getContentResolver().openInputStream(choose),new FileOutputStream(inside));
						runOnUiThread(new Runnable()
						{
							public void run()
							{

								tryDismissDialog(processing_dialog);
								getMainFragment().refreshElements();
								toast(R.string.message_install_success);
							}
						});
					}
					catch(Exception e)
					{
						final String ex=e.getMessage();
						runOnUiThread(new Runnable()
						{
							public void run()
							{
								tryDismissDialog(processing_dialog);
								toast(getString(R.string.message_install_fail) + ex);
							}
						});
					}
				}
			}).start();
			break;
		case CHOOSE_JAVA_CODE:
			new Thread(new Runnable()
			{
				public void run()
				{
					try
					{
						File inside=new File(ServerUtils.getAppDirectory() + "/java/nukkit_library.tar.gz");
						inside.delete();
						inside.getParentFile().mkdirs();
						ServerUtils.copyStream(getContentResolver().openInputStream(choose),new FileOutputStream(inside));
						Runtime.getRuntime()
							.exec(new String[]{ServerUtils.getAppDirectory()+"/busybox","tar","zxf","nukkit_library.tar.gz"},new String[0],new File(ServerUtils
								.getAppDirectory() + "/java"))
							.waitFor();
						inside.delete();
						toast(R.string.message_install_success);
					}
					catch(Exception e)
					{
						toast(getString(R.string.message_install_fail) + "\n" + e.toString());
					}
					runOnUiThread(new Runnable()
					{
						public void run()
						{
							tryDismissDialog(processing_dialog);
						}
					});
				}
			}).start();
			break;
		}
	}

	@Override
	public boolean onCreateOptionsMenu(Menu menu)
	{
		getMenuInflater().inflate(R.menu.main,menu);
		return true;
	}

	@Override
	public boolean onPrepareOptionsMenu(Menu menu)
	{
		boolean show=viewPager.getCurrentItem()==1;
		menu.findItem(R.id.menu_clear).setVisible(show);
		menu.findItem(R.id.menu_copy).setVisible(show);
		menu.findItem(R.id.menu_export).setVisible(show);
		menu.findItem(R.id.menu_kill).setVisible(show);
		return true;
	}

	@Override
	public boolean onOptionsItemSelected(MenuItem item)
	{
		int id=item.getItemId();
		if(id==R.id.menu_clear)
		{
			ConsoleFragment.clearLog();
			return true;
		}
		if(id==R.id.menu_copy)
		{
			ClipboardManager cm=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
			cm.setPrimaryClip(ClipData.newPlainText("ZenithServer_ConsoleLog",ConsoleFragment.getLogText()));
			toast(R.string.message_copied);
			return true;
		}
		if(id==R.id.menu_export)
		{
			Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);
			intent.addCategory(Intent.CATEGORY_OPENABLE);
			intent.setType("text/plain");
			intent.putExtra(Intent.EXTRA_TITLE,"console_log.txt");
			startActivityForResult(intent,100);
			return true;
		}
		if(id==R.id.menu_kill)
		{
			new AlertDialog.Builder(this)
				.setTitle("强制停止服务器")
				.setMessage("强制停止服务器可能会丢失服务器数据，如地图、玩家数据等，请仅在不得已的情况下使用。")
				.setIcon(android.R.drawable.ic_dialog_alert)
				.setPositiveButton("确定停止",(d,w)->{
					ServerUtils.isManualStop=true;
					ServerUtils.killServer();
					stopService(serverIntent);
					getMainFragment().refreshElements();
					toast("服务器已强制停止");
				})
				.setNegativeButton("取消",null)
				.show();
			return true;
		}
		return super.onOptionsItemSelected(item);
	}

	public MainFragment getMainFragment()
	{
		return (MainFragment)pagerAdapter.pages[0];
	}
	
	public SettingsFragment getSettingsFragment()
	{
		return (SettingsFragment)pagerAdapter.pages[2];
	}
	
	public ConsoleFragment getConsoleFragment()
	{
		return (ConsoleFragment)pagerAdapter.pages[1];
	}
	
	@Override
	public void onBackPressed()
	{
		super.onBackPressed();
	}

	@Override
	public boolean handleMessage(Message msg)
	{
		switch(msg.arg1)
		{
		case ACTION_STOP_SERVICE:
			if(serverIntent!=null) stopService(serverIntent);
			if(pagerAdapter!=null) getMainFragment().refreshElements();
			break;
		case ACTION_SERVER_STATE_CHANGED:
			if(pagerAdapter!=null) getMainFragment().refreshElements();
			break;
		case ACTION_SERVER_START_PHASE:
			if(pagerAdapter!=null) getMainFragment().refreshElements();
			break;
		case ACTION_START_FAILED_WARNING:
			runOnUiThread(new Runnable()
			{
				@Override
				public void run()
				{
					try
					{
						new AlertDialog.Builder(MainActivity.this).setTitle(R.string.dialog_start_failed_title)
							.setCancelable(false)
							.setMessage(getString(R.string.dialog_start_failed_message))
							.setPositiveButton(R.string.button_ok,null)
							.create()
							.show();
					}
					catch(Exception e)
					{
						Log.e("ZenithServer","startFailedDialog",e);
					}
				}
			});
			break;
		default:
			return false;
		}
		return true;
	}

	public void toast(int text)
	{
		toast(getString(text));
	}

	public void toast(final String text)
	{
		final MainActivity instance=this;
		runOnUiThread(new Runnable()
		{
			public void run()
			{
				Toast.makeText(instance,text,Toast.LENGTH_SHORT).show();
			}
		});
	}

	public void reloadUrls()
	{
		try
		{
			File file=new File(ServerUtils.getAppFilesDirectory(),"urls.json");
			if(!file.exists())
			{
				copyAsset("urls.json",file);
			}
			if(file.length()<2)
			{
				file.delete();
				reloadUrls();
				return;
			}

			int current_version;
			InputStream is=getAssets().open("urls.json");
			ByteArrayOutputStream baos=new ByteArrayOutputStream();
			byte[] buf2=new byte[4096];int n2;
			while((n2=is.read(buf2))!=-1) baos.write(buf2,0,n2);
			is.close();
			current_version=new JSONObject(new String(baos.toByteArray(),StandardCharsets.UTF_8)).getInt("version");

			is=new FileInputStream(file);
			baos=new ByteArrayOutputStream();
			while((n2=is.read(buf2))!=-1) baos.write(buf2,0,n2);
			is.close();
			JSONObject json=new JSONObject(new String(baos.toByteArray(),StandardCharsets.UTF_8));

			if(!json.has("version") || json.getInt("version")<current_version)
			{
				file.delete();
				reloadUrls();
				return;
			}

			urls_json=json;

			JSONObject jenkins=json.getJSONObject("jenkins");
			{
				JSONArray nukkit=jenkins.getJSONArray("nukkit");
				{
					getMainFragment().jenkins_nukkit=new String[nukkit.length()];
					for(int i=0;i<getMainFragment().jenkins_nukkit.length;i++)
					{
						getMainFragment().jenkins_nukkit[i]=nukkit.getString(i);
					}
				}
				JSONArray pocketmine=jenkins.getJSONArray("pocketmine");
				{
					getMainFragment().jenkins_pocketmine=new String[pocketmine.length()];
					for(int i=0;i<getMainFragment().jenkins_pocketmine.length;i++)
					{
						getMainFragment().jenkins_pocketmine[i]=pocketmine.getString(i);
					}
				}
			}
		}
		catch(Exception e)
		{
			toast(e.toString());
		}
	}

	public boolean openUrlFromJson(String key)
	{
		if(urls_json==null) return false;
		try
		{
			startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(urls_json.getString(key))));
			return true;
		}
		catch(ActivityNotFoundException e)
		{
			toast("Open failed.");
		}
		catch(Exception e)
		{
			toast(e.toString());
		}
		return false;
	}

	public void chooseFile(int code,String title)
	{
		Intent intent=new Intent(Intent.ACTION_GET_CONTENT);
		intent.setType("*/*");
		intent.addCategory(Intent.CATEGORY_OPENABLE);
		Intent sIntent=new Intent("com.sec.android.app.myfiles.PICK_DATA");
		sIntent.addCategory(Intent.CATEGORY_DEFAULT);
		Intent chooserIntent;
		if(getPackageManager().resolveActivity(sIntent,0)!=null)
		{
			chooserIntent=Intent.createChooser(sIntent,title);
			chooserIntent.putExtra(Intent.EXTRA_INITIAL_INTENTS,new Intent[]{intent});
		}
		else
		{
			chooserIntent=Intent.createChooser(intent,title);
		}
		try
		{
			startActivityForResult(chooserIntent,code);
		}
		catch(ActivityNotFoundException e)
		{
			toast("No suitable file chooser.");
		}
	}

	public void downloadFile(String url,File saveTo,final ProgressDialog dialog)
	{
		OutputStream output=null;
		InputStream input=null;
		try
		{
			if(saveTo.exists())
			{
				saveTo.delete();
			}
			URLConnection connection=ServerUtils.openNetConnection(url);
			input=new BufferedInputStream(connection.getInputStream());
			output=new FileOutputStream(saveTo);
			int count;
			long read=0;
			if(dialog!=null)
			{
				final long max=connection.getContentLength();
				runOnUiThread(new Runnable()
				{
					public void run()
					{
						dialog.setMax((int)max / 1024);
					}
				});
			}
			byte[] buffer=new byte[4096];
			while((count=input.read(buffer))>=0)
			{
				output.write(buffer,0,count);
				read+=count;
				if(dialog!=null)
				{
					final int temp=(int)(read / 1000);
					runOnUiThread(new Runnable()
					{
						public void run()
						{
							dialog.setProgress(temp);
						}
					});
				}
			}
			output.close();
			input.close();
			toast(R.string.message_done);
		}
		catch(InterruptedException | InterruptedIOException e)
		{
			toast(R.string.message_interrupted);
		}
		catch(Exception e)
		{
			toast(e.getMessage());
		}
		finally
		{
			try
			{
				if(output!=null)
				{
					output.close();
				}
				if(input!=null)
				{
					input.close();
				}
			}
			catch(Exception e)
			{
				Log.e("ZenithServer","error",e);
			}
		}
	}

	public void showReadmeDialog()
	{
		new AlertDialog.Builder(MainActivity.this).setTitle(R.string.dialog_readme_title)
			.setCancelable(false)
			.setMessage(getString(R.string.dialog_readme_message))
			.setNegativeButton(R.string.dialog_readme_exit,new DialogInterface.OnClickListener()
			{
				@Override
				public void onClick(DialogInterface dialog,int which)
				{
					finish();
				}
			})
			.setPositiveButton(R.string.dialog_readme_continue,new DialogInterface.OnClickListener()
			{
				@Override
				public void onClick(DialogInterface dialog,int which)
				{
					ConfigProvider.set("FirstRun",false);
				}
			})
			.create()
			.show();
	}

	public String getInternetString(String url)
	{
		try
		{
			BufferedReader reader=new BufferedReader(new InputStreamReader(ServerUtils.openNetConnection(url)
				.getInputStream()));
			StringBuilder sb=new StringBuilder();
			String line;
			while((line=reader.readLine())!=null)
			{
				sb.append(line).append('\r');
			}
			reader.close();
			return sb.toString();
		}
		catch(InterruptedException | InterruptedIOException e)
		{
			toast(R.string.message_interrupted);
		}
		catch(Exception e)
		{
			toast(e.toString());
		}
		return null;
	}

	public void downloadServer(String jenkins,File saveTo,final ProgressDialog dialog)
	{
		try
		{
			JSONObject json=new JSONObject(getInternetString(jenkins + "lastSuccessfulBuild/api/json"));
			JSONArray artifacts=json.getJSONArray("artifacts");
			if(artifacts.length()<=0)
			{
				throw new Exception(getString(R.string.message_no_artifacts));
			}
			if(artifacts.length()>1)
			{
				// F**k PMMP
				for(int i=0;i<artifacts.length();i++)
				{
					String check=artifacts.getJSONObject(i).getString("fileName").toLowerCase();
					if(check.contains("pocketmine"))
					{
						json=artifacts.getJSONObject(i);
						break;
					}
				}
				if(!json.has("relativePath"))
				{
					throw new Exception(getString(R.string.message_no_artifacts));
				}
			}
			else
			{
				json=artifacts.getJSONObject(0);
			}
			dialog.setOnDismissListener(new DialogInterface.OnDismissListener()
			{
				@Override
				public void onDismiss(DialogInterface dialog)
				{
					getMainFragment().refreshElements();
				}
			});
			downloadFile(jenkins + "lastSuccessfulBuild/artifact/" + json.getString("relativePath") + "?time=" + System
				.currentTimeMillis(),saveTo,dialog);
		}
		catch(Exception e)
		{
			toast(e.toString());
		}
	}

	public void copyAsset(String name,File target) throws Exception
	{
		target.delete();
		ServerUtils.copyStream(getAssets().open(name),new FileOutputStream(target));
	}

	public void alertABIWarning(final String name,final DialogInterface.OnClickListener onclick)
	{
		runOnUiThread(new Runnable()
		{
			@Override
			public void run()
			{
				try
				{
					new AlertDialog.Builder(MainActivity.this).setTitle(R.string.dialog_abi_title)
						.setCancelable(false)
						.setMessage(getString(R.string.dialog_abi_message).replace("%binary",name))
						.setNegativeButton(R.string.dialog_abi_exit,new DialogInterface.OnClickListener()
						{
							@Override
							public void onClick(DialogInterface dialog,int which)
							{
								finish();
							}
						})
						.setPositiveButton(R.string.dialog_abi_ignore,onclick)
						.create()
						.show();
	}
				catch(Exception e)
				{
					Log.e("ZenithServer","alertABIWarning",e);
				}
			}
		});
	}

	public static void tryDismissDialog(Dialog dialog)
	{
		try
		{
			if(dialog!=null && dialog.isShowing())
			{
				Context context=((ContextWrapper)dialog.getContext()).getBaseContext();
				if(context instanceof Activity)
				{
					if(!((Activity)context).isFinishing() && !((Activity)context).isDestroyed())
					{
						dialog.dismiss();
					}
				}
				else
				{
					dialog.dismiss();
				}
			}
		}
		catch(Exception e)
		{
			Log.e("ZenithServer","tryDismissDialog",e);
		}
	}

	private class TabPagerAdapter extends FragmentStateAdapter
	{
		final Fragment[] pages={new MainFragment(),new ConsoleFragment(),new SettingsFragment(),new ServerAssistantFragment()};

		public TabPagerAdapter(MainActivity activity)
		{
			super(activity);
		}

		@Override
		public int getItemCount()
		{
			return 4;
		}

		@Override
		public Fragment createFragment(int position)
		{
			return pages[position];
		}
	}
}
