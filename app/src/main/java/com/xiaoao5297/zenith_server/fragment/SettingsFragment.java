package com.xiaoao5297.zenith_server.fragment;

import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.*;
import android.os.*;

import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;

import com.xiaoao5297.zenith_server.R;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.*;

import com.xiaoao5297.zenith_server.activity.*;
import com.xiaoao5297.zenith_server.activity.MainActivity;
import com.xiaoao5297.zenith_server.exception.*;
import com.xiaoao5297.zenith_server.utils.*;

public class SettingsFragment extends PreferenceFragmentCompat
{
	public MainActivity main=null;
	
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
	public void onCreatePreferences(Bundle savedInstanceState,String rootKey)
	{
		getPreferenceManager().setSharedPreferencesName("config");
		setPreferencesFromResource(R.xml.config,rootKey);
		findPreference("ANSIMode").setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener()
		{
			@Override
			public boolean onPreferenceChange(Preference preference,Object newValue)
			{
				MainActivity.ansiMode=(boolean)newValue;
				return true;
			}
		});
		findPreference("button_install_php").setOnPreferenceClickListener(new Preference.OnPreferenceClickListener()
		{
			@Override
			public boolean onPreferenceClick(Preference preference)
			{
				showPhpVersionDialog();
				return false;
			}
		});
		findPreference("button_install_php_manually").setOnPreferenceClickListener(new Preference.OnPreferenceClickListener()
		{
			@Override
			public boolean onPreferenceClick(Preference preference)
			{
				new AlertDialog.Builder(main).setIcon(android.R.drawable.ic_dialog_alert)
					.setTitle(R.string.alert_install_php_title)
					.setMessage(R.string.alert_install_php_message)
					.setPositiveButton(R.string.button_ok,new DialogInterface.OnClickListener()
					{
						@Override
						public void onClick(DialogInterface dialog,int which)
						{
							main.chooseFile(MainActivity.CHOOSE_PHP_CODE,getString(R.string.message_choose_php));
						}
					})
					.setNegativeButton(R.string.button_cancel,null)
					.show();
				return false;
			}
		});
		findPreference("button_install_java").setOnPreferenceClickListener(new Preference.OnPreferenceClickListener()
		{
			@Override
			public boolean onPreferenceClick(Preference preference)
			{
				main.chooseFile(MainActivity.CHOOSE_JAVA_CODE,getString(R.string.message_choose_java));
				return false;
			}
		});
		findPreference("button_download_binaries").setOnPreferenceClickListener(new Preference.OnPreferenceClickListener()
		{
			@Override
			public boolean onPreferenceClick(Preference preference)
			{
				main.openUrlFromJson("binaries_download");
				return false;
			}
		});

		findPreference("button_readme").setOnPreferenceClickListener(new Preference.OnPreferenceClickListener()
		{
			@Override
			public boolean onPreferenceClick(Preference preference)
			{
				main.showReadmeDialog();
				return false;
			}
		});
		findPreference("button_console_font").setOnPreferenceClickListener(new Preference.OnPreferenceClickListener()
		{
			@Override
			public boolean onPreferenceClick(Preference preference)
			{
				final String[] fontNames={"系统默认","JetBrains Mono","Source Code Pro","Monaspace","Fira Code"};
				final String[] fontFiles={"default","JetBrainsMono.ttf","SourceCode.ttf","Monaspace.otf","FiraCode.ttf"};
				new AlertDialog.Builder(main)
					.setTitle("选择控制台字体")
					.setItems(fontNames,new DialogInterface.OnClickListener()
					{
						@Override
						public void onClick(DialogInterface dialog,int which)
						{
							ConfigProvider.set("ConsoleFont",fontFiles[which]);
							findPreference("button_console_font").setSummary(fontNames[which]);
						}
					})
					.setNegativeButton("取消",null)
					.show();
				return false;
			}
		});
		findPreference("button_console_wrap").setOnPreferenceClickListener(new Preference.OnPreferenceClickListener()
		{
			@Override
			public boolean onPreferenceClick(Preference preference)
			{
				final String[] names={"不换行","保留词语换行"};
				final String[] values={"nowrap","wrap"};
				String cur=ConfigProvider.getString("ConsoleWrap","wrap");
				int checked=0;
				for(int i=0;i<values.length;i++) if(values[i].equals(cur)) checked=i;
				new AlertDialog.Builder(main)
					.setTitle("换行模式")
					.setSingleChoiceItems(names,checked,new DialogInterface.OnClickListener()
					{
						@Override
						public void onClick(DialogInterface dialog,int which)
					{
						ConfigProvider.set("ConsoleWrap",values[which]);
						findPreference("button_console_wrap").setSummary(names[which]);
						dialog.dismiss();
					}
					})
					.setNegativeButton("取消",null)
					.show();
				return false;
			}
		});
		findPreference("button_editor_font").setOnPreferenceClickListener(new Preference.OnPreferenceClickListener()
		{
			@Override
			public boolean onPreferenceClick(Preference preference)
			{
				final String[] fontNames={"系统默认","JetBrains Mono","Source Code Pro","Monaspace","Fira Code"};
				final String[] fontFiles={"default","JetBrainsMono.ttf","SourceCode.ttf","Monaspace.otf","FiraCode.ttf"};
				new AlertDialog.Builder(main)
					.setTitle("选择编辑器字体")
					.setItems(fontNames,new DialogInterface.OnClickListener()
					{
						@Override
						public void onClick(DialogInterface dialog,int which)
						{
							ConfigProvider.set("EditorFont",fontFiles[which]);
							findPreference("button_editor_font").setSummary(fontNames[which]);
						}
					})
					.setNegativeButton("取消",null)
					.show();
				return false;
			}
		});
	}
	
	private void showPhpVersionDialog()
	{
		if(MainActivity.phpInfoJson==null)
		{
			main.toast(getString(R.string.message_no_php_versions));
			return;
		}
		final JSONObject info=MainActivity.phpInfoJson;
		JSONArray keyArray=info.names();
		final String[] keys=new String[keyArray.length()];
		for(int i=0;i<keys.length;i++)
		{
			try { keys[i]=keyArray.getString(i); } catch(Exception e) { keys[i]=""; }
		}
		final String[] names=new String[keys.length];
		for(int i=0;i<keys.length;i++)
		{
			try
			{
				JSONObject ver=info.getJSONObject(keys[i]);
				names[i]="PHP "+ver.getString("version");
			}
			catch(Exception e)
			{
				names[i]=keys[i];
			}
		}
		new AlertDialog.Builder(main)
			.setTitle(R.string.dialog_php_version_title)
			.setItems(names,new DialogInterface.OnClickListener()
			{
				@Override
				public void onClick(DialogInterface dialog,int which)
				{
					showPhpDetailDialog(keys[which]);
				}
			})
			.setNegativeButton(R.string.button_cancel,null)
			.show();
	}
	
	private void showPhpDetailDialog(final String key)
	{
		try
		{
			final JSONObject version=MainActivity.phpInfoJson.getJSONObject(key);
			StringBuilder info=new StringBuilder();
			info.append(getString(R.string.label_php_version)).append(": PHP ").append(version.getString("version")).append("\n");
			String desc=version.optString("description","");
			if(!desc.isEmpty())
			{
				info.append("\n").append(desc).append("\n");
			}
			info.append("\n").append(getString(R.string.label_php_extensions)).append(":\n");
			org.json.JSONArray exts=version.getJSONArray("extension");
			for(int i=0;i<exts.length();i++)
			{
				if(i>0) info.append(", ");
				info.append(exts.getString(i));
			}
			
			new AlertDialog.Builder(main)
				.setTitle("PHP "+version.getString("version"))
				.setMessage(info.toString())
				.setPositiveButton(R.string.button_install,new DialogInterface.OnClickListener()
				{
					@Override
					public void onClick(DialogInterface dialog,int which)
					{
						installPhpVersion(key);
					}
				})
				.setNegativeButton(R.string.button_cancel,null)
				.show();
		}
		catch(Exception e)
		{
			main.toast(e.toString());
		}
	}
	
	private void installPhpVersion(final String filename)
	{
		final ProgressDialog processing_dialog=new ProgressDialog(main);
		processing_dialog.setCancelable(false);
		processing_dialog.setMessage(getString(R.string.message_installing));
		processing_dialog.show();
		new Thread(new Runnable()
		{
			public void run()
			{
				try
				{
					ServerUtils.installPhpFromAsset(main,filename);
					main.runOnUiThread(new Runnable()
					{
						public void run()
						{
							MainActivity.tryDismissDialog(processing_dialog);
							main.getMainFragment().refreshElements();
							main.toast(R.string.message_install_success);
						}
					});
				}
				catch(final Exception e)
				{
					main.runOnUiThread(new Runnable()
					{
						public void run()
						{
							MainActivity.tryDismissDialog(processing_dialog);
							main.toast(getString(R.string.message_install_fail) + "\n" + e.toString());
						}
					});
				}
			}
		}).start();
	}
}
