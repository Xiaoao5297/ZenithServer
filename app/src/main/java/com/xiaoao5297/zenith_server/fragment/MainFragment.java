package com.xiaoao5297.zenith_server.fragment;

import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;

import androidx.fragment.app.Fragment;

import com.xiaoao5297.zenith_server.R;

import com.xiaoao5297.zenith_server.activity.MainActivity;
import com.xiaoao5297.zenith_server.utils.ConfigProvider;
import com.xiaoao5297.zenith_server.utils.ServerUtils;

import static com.xiaoao5297.zenith_server.activity.MainActivity.*;

public class MainFragment extends Fragment implements View.OnClickListener
{
	public MainActivity main=null;
	
	public String[] jenkins_nukkit, jenkins_pocketmine;
	
	public TextView label_path_tip=null;
	public Button button_start=null, button_stop=null, button_mount=null;
	public RadioButton radio_pocketmine=null, radio_nukkit=null;

	public MainFragment()
	{
	
	}
	
	@Override
	public void onAttach(Context context)
	{
		if(!(context instanceof MainActivity))
		{
			throw new RuntimeException("Invalid activity attach event.");
		}
		main=(MainActivity)context;
		super.onAttach(context);
	}
	
	@Override
	public void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
		setHasOptionsMenu(false);
	}
	
	@Override
	public View onCreateView(LayoutInflater inflater,ViewGroup container,Bundle savedInstanceState)
	{
		return inflater.inflate(R.layout.fragment_main,container,false);
	}
	
	@Override
	public void onStart()
	{
		View root=getView();
		if(root!=null) root.findViewById(R.id.label_copyright).setOnClickListener(this);
		
		label_path_tip=main.findViewById(R.id.label_path_tip);
		
		button_stop=main.findViewById(R.id.button_stop);
		button_stop.setOnClickListener(this);
		button_start=main.findViewById(R.id.button_start);
		button_start.setOnClickListener(this);
		button_mount=main.findViewById(R.id.button_mount);
		button_mount.setOnClickListener(this);
		View rootView=getView();
		if(rootView!=null) rootView.findViewById(R.id.button_restart).setOnClickListener(this);
		
		setButtonIcons();
		
		radio_nukkit=main.findViewById(R.id.radio_nukkit);
		radio_nukkit.setChecked(nukkitMode);
		radio_nukkit.setOnClickListener(this);
		radio_pocketmine=main.findViewById(R.id.radio_pocketmine);
		radio_pocketmine.setChecked(!nukkitMode);
		radio_pocketmine.setOnClickListener(this);

		refreshElements();
		
		super.onStart();
	}
	

	@Override
	public void onClick(View v)
	{
		int id=v.getId();
		if(id==R.id.label_copyright)
		{
			main.openUrlFromJson("source_code");
		}
		else if(id==R.id.button_start)
		{
			if(nukkitMode && ConfigProvider.getBoolean("AutoMountJava",false) && ServerUtils.javaLibraryNotFound())
			{
				final ProgressDialog processing_dialog=new ProgressDialog(main);
				processing_dialog.setCancelable(false);
				processing_dialog.setMessage(getString(R.string.message_running));
				processing_dialog.show();
				new Thread(new Runnable()
				{
					public void run()
					{
						try
						{
							ServerUtils.mountJavaLibrary();
							main.runOnUiThread(new Runnable()
							{
								public void run()
								{
									tryDismissDialog(processing_dialog);
									main.startService(serverIntent);
									ServerUtils.runServer();
									refreshElements();
								}
							});
						}
						catch(final Exception e)
						{
							main.runOnUiThread(new Runnable()
							{
								public void run()
								{
									tryDismissDialog(processing_dialog);
									main.toast(e.toString());
								}
							});
						}
					}
				}).start();
			}
			else
			{
				main.startService(serverIntent);
				ServerUtils.runServer();
			}
			refreshElements();
		}
		else if(id==R.id.button_stop)
		{
			if(ServerUtils.isRunning())
			{
				ServerUtils.isManualStop=true;
				ServerUtils.writeCommand("stop");
			}
		}
		else if(id==R.id.button_restart)
		{
			if(ServerUtils.isRunning())
			{
				ServerUtils.restartServer();
				refreshElements();
			}
		}
		else if(id==R.id.button_mount)
		{
			final ProgressDialog processing_dialog=new ProgressDialog(main);
			processing_dialog.setCancelable(false);
			processing_dialog.setMessage(getString(R.string.message_running));
			processing_dialog.show();
			new Thread(new Runnable()
			{
				public void run()
				{
					try
					{
						ServerUtils.mountJavaLibrary();
						main.runOnUiThread(new Runnable()
						{
							public void run()
							{
								tryDismissDialog(processing_dialog);
								refreshElements();
								main.toast(R.string.message_done);
							}
						});
					}
					catch(final Exception e)
					{
						main.runOnUiThread(new Runnable()
						{
							public void run()
							{
								tryDismissDialog(processing_dialog);
								main.toast(e.toString());
							}
						});
					}
				}
			}).start();
		}
		else if(id==R.id.radio_pocketmine)
		{
			ConfigProvider.set("NukkitMode",nukkitMode=false);
		}
		else if(id==R.id.radio_nukkit)
		{
			ConfigProvider.set("NukkitMode",nukkitMode=true);
		}
		else
		{
			return;
		}
		refreshElements();
	}
	private void setButtonIcons()
	{
		int dp6=Math.round(6*main.getResources().getDisplayMetrics().density);
		button_mount.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_folder,0,0,0);
		button_mount.setCompoundDrawablePadding(dp6);
		TextView mgmt=(TextView)main.findViewById(R.id.label_management);
		mgmt.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_dns,0,0,0);
		mgmt.setCompoundDrawablePadding(dp6);
		TextView type=(TextView)main.findViewById(R.id.label_type);
		type.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_language,0,0,0);
		type.setCompoundDrawablePadding(dp6);
	}
	
	public void refreshElements()
	{
		boolean running=ServerUtils.isRunning();
		boolean starting=ServerUtils.isStarting();
		button_stop.setEnabled(running || starting);
		button_mount.setEnabled(!running && !starting);
		radio_nukkit.setEnabled(!running && !starting);
		radio_pocketmine.setEnabled(!running && !starting);
		
		if(!ServerUtils.installedServerSoftware())
		{
			running=true;
		}
		if(nukkitMode)
		{
			button_mount.setEnabled(false);
			button_mount.setVisibility(ConfigProvider.getBoolean("AutoMountJava",false) ? View.GONE : View.VISIBLE);
			label_path_tip.setText(R.string.label_nukkit_to);
			if(!ServerUtils.installedJava())
			{
				running=true;
			}
			else if(ServerUtils.javaLibraryNotFound() && !ConfigProvider.getBoolean("AutoMountJava",false))
			{
				running=true;
				button_mount.setEnabled(true);
			}
		}
		else
		{
			button_mount.setVisibility(View.GONE);
			label_path_tip.setText(R.string.label_pocketMine_to);
			if(!ServerUtils.installedPHP())
			{
				running=true;
			}
		}
		button_start.setEnabled(!running && !starting);
	}
}
