package moe.berd.pocket_server.activity;

import android.os.Bundle;
import android.text.method.ScrollingMovementMethod;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.switchmaterial.SwitchMaterial;
import net.fengberd.minecraftpe_server.R;
import moe.berd.pocket_server.utils.ConfigProvider;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class FrpActivity extends AppCompatActivity
{
	private ListView listView;
	private List<FrpConfig> configList=new ArrayList<>();
	private java.util.Map<String,Process> runningProcesses=new java.util.HashMap<>();
	private String expandedName=null;

	private File getConfigDir(){return new File(getFilesDir(),"frp_configs");}
	private File getFrpcFile(){return new File(getFilesDir(),"frpc");}
	private File getLogFile(String name){return new File(getConfigDir(),name+".log");}

	@Override
	protected void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
		setTitle("内网穿透");

		LinearLayout layout=new LinearLayout(this);
		layout.setOrientation(LinearLayout.VERTICAL);
		layout.setBackgroundColor(0xFF1B1B1F);

		listView=new ListView(this);
		listView.setBackgroundColor(0xFF1B1B1F);
		listView.setDivider(null);
		listView.setPadding(10,10,10,10);

		layout.addView(listView,new LinearLayout.LayoutParams(-1,-1));

		setContentView(layout);
		installFrpc();
		loadConfigs();
	}

	@Override
	protected void onResume()
	{
		super.onResume();
		// 恢复之前正在运行的隧道标记
		for(FrpConfig cfg:configList)
		{
			if("true".equals(ConfigProvider.getString("FrpcActive_"+cfg.name,"")))
			{
				if(!runningProcesses.containsKey(cfg.name))
					runningProcesses.put(cfg.name,null);
			}
			else
			{
				runningProcesses.remove(cfg.name);
			}
		}
		refreshList();
	}

	@Override
	public boolean onCreateOptionsMenu(Menu menu)
	{
		MenuItem item=menu.add(0,1,0,"添加配置");
		item.setIcon(R.drawable.ic_add);
		item.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
		return true;
	}

	@Override
	public boolean onOptionsItemSelected(MenuItem item)
	{
		if(item.getItemId()==1){showAddDialog();return true;}
		return super.onOptionsItemSelected(item);
	}

	private void installFrpc()
	{
		try
		{
			File target=getFrpcFile();
			if(!target.exists())
			{
				InputStream is=getAssets().open("frp/frpc");
				FileOutputStream os=new FileOutputStream(target);
				byte[] buf=new byte[8192];
				int len;
				while((len=is.read(buf))!=-1) os.write(buf,0,len);
				is.close();os.close();
				target.setExecutable(true,true);
			}
		}
		catch(Exception e){Toast.makeText(this,"安装frpc失败: "+e.getMessage(),Toast.LENGTH_SHORT).show();}
	}

	private void loadConfigs()
	{
		configList.clear();
		File dir=getConfigDir();
		if(!dir.exists()) dir.mkdirs();
		File[] files=dir.listFiles();
		if(files!=null) for(File f:files)
		{
			if(f.getName().endsWith(".json")) try
			{
				BufferedReader br=new BufferedReader(new InputStreamReader(new FileInputStream(f),StandardCharsets.UTF_8));
				StringBuilder sb=new StringBuilder();String line;
				while((line=br.readLine())!=null)sb.append(line);
				br.close();
				org.json.JSONObject obj=new org.json.JSONObject(sb.toString());
				configList.add(new FrpConfig(
					obj.getString("name"),obj.getString("filename"),
					obj.getString("content"),obj.optLong("createdTime",0)));
			}catch(Exception ignored){}
		}
		refreshList();
	}

	private void saveConfig(FrpConfig config)
	{
		File dir=getConfigDir();if(!dir.exists())dir.mkdirs();
		try
		{
			org.json.JSONObject obj=new org.json.JSONObject();
			obj.put("name",config.name);obj.put("filename",config.filename);
			obj.put("content",config.content);obj.put("createdTime",config.createdTime);
			FileOutputStream fos=new FileOutputStream(new File(dir,config.name+".json"));
			fos.write(obj.toString().getBytes(StandardCharsets.UTF_8));fos.close();
		}
		catch(Exception e){Toast.makeText(this,"保存失败: "+e.getMessage(),Toast.LENGTH_SHORT).show();}
	}

	private void refreshList()
	{
		listView.setAdapter(new ArrayAdapter<FrpConfig>(this,R.layout.frp_list_item,configList)
		{
			@Override
			public View getView(int pos,View v,ViewGroup parent)
			{
				if(v==null)v=getLayoutInflater().inflate(R.layout.frp_list_item,null);
				FrpConfig item=getItem(pos);
				boolean running=runningProcesses.containsKey(item.name);

				TextView tvName=v.findViewById(R.id.frp_item_name);
				SwitchMaterial sw=v.findViewById(R.id.frp_item_switch);
				final TextView logView=v.findViewById(R.id.frp_item_log);
				View header=v.findViewById(R.id.frp_item_header);
				View expandBtn=v.findViewById(R.id.frp_item_expand);
				expandBtn.setOnClickListener(view->{
					if(item.name.equals(expandedName))
					{
						expandedName=null;
						logView.setVisibility(View.GONE);
					}
					else
					{
						expandedName=item.name;
						logView.setVisibility(View.VISIBLE);
					}
				});

				View moreBtn=v.findViewById(R.id.frp_item_more);
				moreBtn.setOnClickListener(view->showItemMenu(item));

				tvName.setText(item.name);
				sw.setChecked(running);

				// 点击开关控制启动/停止
				sw.setOnCheckedChangeListener(null);
				sw.setOnCheckedChangeListener((buttonView,isChecked)->{
					if(isChecked)startFrpc(item);
					else stopFrpc(item.name);
				});

				// 点击头部展开/收起日志
				header.setOnClickListener(view->{
					if(item.name.equals(expandedName))
					{
						expandedName=null;
						logView.setVisibility(View.GONE);
					}
					else
					{
						expandedName=item.name;
						logView.setVisibility(View.VISIBLE);
					}
				});

				// 运行中展开，或手动展开
				boolean showLog=running||item.name.equals(expandedName);
				logView.setVisibility(showLog?View.VISIBLE:View.GONE);
				logView.setMovementMethod(ScrollingMovementMethod.getInstance());
				// 加载已有的日志文件
				File logFile=getLogFile(item.name);
				if(logFile.exists()&&logView.getText().length()==0)
				{
					try
					{
						BufferedReader r=new BufferedReader(new InputStreamReader(new FileInputStream(logFile),StandardCharsets.UTF_8));
						StringBuilder sb=new StringBuilder();String l;
						while((l=r.readLine())!=null){sb.append(l).append("\n");}
						r.close();
						logView.setText(sb.toString());
					}
					catch(Exception ignored){}
				}
				logView.setOnTouchListener((v2,event)->{
					v2.getParent().requestDisallowInterceptTouchEvent(true);
					return false;
				});
				setupLogFont(logView);

				return v;
			}
		});
	}

	private void startFrpc(FrpConfig config)
	{
		try
		{
			File configFile=new File(getFilesDir(),"frpc_"+config.name+".toml");
			FileOutputStream fos=new FileOutputStream(configFile);
			fos.write(config.content.getBytes(StandardCharsets.UTF_8));fos.close();

			ProcessBuilder pb=new ProcessBuilder(getFrpcFile().getAbsolutePath(),"-c",configFile.getAbsolutePath());
			pb.redirectErrorStream(true);
			pb.directory(getFilesDir());
			Process process=pb.start();
			runningProcesses.put(config.name,process);
			ConfigProvider.set("FrpcActive_"+config.name,"true");
			expandedName=config.name;
			refreshList();

			BufferedReader br=new BufferedReader(new InputStreamReader(process.getInputStream(),StandardCharsets.UTF_8));
			final String name=config.name;
			final Process proc=process;
			final File logFile=getLogFile(name);
			logFile.delete();
			new Thread(()->{
				try
				{
					String l;
					while((l=br.readLine())!=null)
					{
						final String fl=stripAnsi(l);
						try{FileOutputStream lfos=new FileOutputStream(logFile,true);lfos.write((fl+"\n").getBytes(StandardCharsets.UTF_8));lfos.close();}catch(Exception ignored2){}
						runOnUiThread(()->{
							TextView tv=findLogView(name);
							if(tv!=null)tv.append(fl+"\n");
						});
					}
				}
				catch(Exception ignored){}
				try
				{
					int code=proc.waitFor();
					runOnUiThread(()->{
						TextView tv=findLogView(name);
						if(tv!=null)tv.append("\n[进程已退出, 退出码: "+code+"]\n");
					});
				}
				catch(Exception ignored){}
			}).start();
		}
		catch(Exception e)
		{
			Toast.makeText(this,"启动失败: "+e.getMessage(),Toast.LENGTH_SHORT).show();
		}
	}

	private void showItemMenu(final FrpConfig config)
	{
		new AlertDialog.Builder(this)
			.setTitle(config.name)
			.setItems(new String[]{"编辑","删除"},(d,w)->{
				if(w==0) showEditDialog(config);
				else deleteConfig(config);
			})
			.setNegativeButton("取消",null)
			.show();
	}

	private void showEditDialog(final FrpConfig config)
	{
		LinearLayout layout=new LinearLayout(this);
		layout.setOrientation(LinearLayout.VERTICAL);
		layout.setPadding(40,20,40,20);

		EditText nameInput=new EditText(this);
		nameInput.setText(config.name);
		layout.addView(nameInput);

		final String[] suffixes={"toml","ini","json","yaml","yml"};
		final Spinner spinner=new Spinner(this);
		ArrayAdapter<String> spinAdapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,suffixes);
		spinAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
		spinner.setAdapter(spinAdapter);
		String curExt=config.filename.contains(".")?config.filename.substring(config.filename.lastIndexOf('.')+1):"toml";
		for(int i=0;i<suffixes.length;i++) if(suffixes[i].equals(curExt)){spinner.setSelection(i);break;}
		LinearLayout row=new LinearLayout(this);
		row.setOrientation(LinearLayout.HORIZONTAL);
		row.addView(new TextView(this){{setText("后缀: ");setTextColor(0xFFCCCCCC);setPadding(0,10,10,10);}});
		row.addView(spinner);
		layout.addView(row);

		EditText contentInput=new EditText(this);
		contentInput.setText(config.content);
		contentInput.setMinLines(10);
		contentInput.setTypeface(android.graphics.Typeface.MONOSPACE);
		contentInput.setTextSize(12);
		layout.addView(contentInput);

		new AlertDialog.Builder(this)
			.setTitle("编辑配置")
			.setView(layout)
			.setPositiveButton("保存",(d,w)->{
				String name=nameInput.getText().toString().trim();
				String content=contentInput.getText().toString().trim();
				if(name.isEmpty()||content.isEmpty())
				{Toast.makeText(this,"名称和内容不能为空",Toast.LENGTH_SHORT).show();return;}
				String suffix=suffixes[spinner.getSelectedItemPosition()];
				if(runningProcesses.containsKey(config.name))
					stopFrpc(config.name);
				// 删除旧文件
				File oldFile=new File(getConfigDir(),config.name+".json");
				oldFile.delete();
				if(!name.equals(config.name))
				{
					File oldCfgFile=new File(getFilesDir(),"frpc_"+config.filename);
					oldCfgFile.delete();
				}
				config.name=name;
				config.filename=name+"."+suffix;
				config.content=content;
				saveConfig(config);
				loadConfigs();
				Toast.makeText(this,"已更新: "+name,Toast.LENGTH_SHORT).show();
			})
			.setNegativeButton("取消",null)
			.show();
	}

	private void deleteConfig(FrpConfig config)
	{
		new AlertDialog.Builder(this)
			.setTitle("删除配置")
			.setMessage("确定要删除「"+config.name+"」吗？")
			.setPositiveButton("删除",(d,w)->{
				new File(getConfigDir(),config.name+".json").delete();
				new File(getFilesDir(),"frpc_"+config.filename).delete();
				configList.remove(config);
				refreshList();
				Toast.makeText(this,"已删除",Toast.LENGTH_SHORT).show();
			})
			.setNegativeButton("取消",null)
			.show();
	}

	private static String stripAnsi(String s)
	{
		return s.replaceAll("\u001B\\[[;\\d]*[A-Za-z]","").replaceAll("\u001B","");
	}

	private void setupLogFont(TextView tv)
	{
		String fontFile=ConfigProvider.getString("ConsoleFont","default");
		if(!"default".equals(fontFile))
		{
			try
			{
				android.graphics.Typeface tf=android.graphics.Typeface.createFromAsset(
					getAssets(),"fonts/"+fontFile);
				tv.setTypeface(tf);
			}
			catch(Exception ignored){}
		}
	}

	private TextView findLogView(String configName)
	{
		for(int i=0;i<listView.getChildCount();i++)
		{
			View row=listView.getChildAt(i);
			TextView tvName=row.findViewById(R.id.frp_item_name);
			if(tvName!=null&&configName.equals(tvName.getText().toString()))
				return row.findViewById(R.id.frp_item_log);
		}
		return null;
	}

	private void stopFrpc(String name)
	{
		Process p=runningProcesses.remove(name);
		if(p!=null)
		{
			p.destroy();
			try { p.waitFor(); } catch(Exception ignored){}
		}
		ConfigProvider.set("FrpcActive_"+name,"");
		// 通过 Process.destroy 杀死残留进程
		try
		{
			for(Process proc:runningProcesses.values())
			{
				if(proc!=null) proc.destroy();
			}
		}
		catch(Exception ignored){}
		refreshList();
	}

	private void showAddDialog()
	{
		LinearLayout layout=new LinearLayout(this);
		layout.setOrientation(LinearLayout.VERTICAL);
		layout.setPadding(40,20,40,20);

		EditText nameInput=new EditText(this);
		nameInput.setHint("配置名称（如: 我的服务器）");
		layout.addView(nameInput);

		final String[] suffixes={"toml","ini","json","yaml","yml"};
		final Spinner spinner=new Spinner(this);
		ArrayAdapter<String> spinAdapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,suffixes);
		spinAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
		spinner.setAdapter(spinAdapter);
		LinearLayout row=new LinearLayout(this);
		row.setOrientation(LinearLayout.HORIZONTAL);
		row.addView(new TextView(this){{
			setText("后缀: ");setTextColor(0xFFCCCCCC);
			setPadding(0,10,10,10);
		}});
		row.addView(spinner);
		layout.addView(row);

		EditText contentInput=new EditText(this);
		contentInput.setHint("配置文件内容");
		contentInput.setMinLines(10);
		contentInput.setTypeface(android.graphics.Typeface.MONOSPACE);
		contentInput.setTextSize(12);
		layout.addView(contentInput);

		new AlertDialog.Builder(this)
			.setTitle("添加FRP配置")
			.setView(layout)
			.setPositiveButton("保存",(d,w)->{
				String name=nameInput.getText().toString().trim();
				String content=contentInput.getText().toString().trim();
				if(name.isEmpty()||content.isEmpty())
				{Toast.makeText(this,"名称和内容不能为空",Toast.LENGTH_SHORT).show();return;}
				String suffix=suffixes[spinner.getSelectedItemPosition()];
				FrpConfig cfg=new FrpConfig(name,name+"."+suffix,content,System.currentTimeMillis());
				saveConfig(cfg);configList.add(cfg);refreshList();
				Toast.makeText(this,"已添加: "+name,Toast.LENGTH_SHORT).show();
			})
			.setNegativeButton("取消",null)
			.show();
	}
}
