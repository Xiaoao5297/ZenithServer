package com.xiaoao5297.zenith_server.activity;

import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.xiaoao5297.zenith_server.R;
import com.xiaoao5297.zenith_server.utils.ConfigProvider;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class BackupActivity extends AppCompatActivity
{
	private String basePath;
	private File destDir;
	private LinearLayout fileListLayout;
	private TextView destPathText, statusText;
	private Spinner intervalSpinner;
	private Handler timerHandler=new Handler();
	private Runnable timerRunnable;
	private boolean timerRunning=false;
	private List<FileItem> fileItems=new ArrayList<>();

	private static class FileItem
	{
		String path; boolean isDir; boolean checked;
		FileItem(String p,boolean d){path=p;isDir=d;}
		String name(){return path.substring(path.lastIndexOf('/')+1);}
	}

	@Override
	protected void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
		setTitle("自动备份");

		basePath=Environment.getExternalStorageDirectory().getAbsolutePath()
			+ (ConfigProvider.getBoolean("NukkitMode",false) ? "/Nukkit" : "/PocketMine");
		String savedDest=ConfigProvider.getString("BackupDest","");
		destDir=savedDest.isEmpty()?new File(basePath,"backups"):new File(savedDest);
		if(!destDir.exists())destDir.mkdirs();

		final ScrollView scroll=new ScrollView(this);
		LinearLayout layout=new LinearLayout(this);
		layout.setOrientation(LinearLayout.VERTICAL);
		layout.setBackgroundColor(0xFF1B1B1F);
		layout.setPadding(20,20,20,20);

		// 标题
		TextView title=new TextView(this);
		title.setText("备份目录: "+basePath);
		title.setTextColor(0xFFFFFFFF);
		title.setTextSize(15);
		title.setPadding(0,0,0,10);
		layout.addView(title);

		// 目标路径
		LinearLayout destRow=new LinearLayout(this);
		destRow.setOrientation(LinearLayout.HORIZONTAL);
		destRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
		destPathText=new TextView(this);
		destPathText.setText("保存到: "+destDir.getAbsolutePath());
		destPathText.setTextColor(0xFFAAAAAA);
		destPathText.setTextSize(13);
		destPathText.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
		destRow.addView(destPathText);
		Button changeDest=new Button(this);
		changeDest.setText("更改");
		changeDest.setOnClickListener(v->showDestPicker());
		destRow.addView(changeDest);
		layout.addView(destRow);

		// 间隔设置
		LinearLayout intervalRow=new LinearLayout(this);
		intervalRow.setOrientation(LinearLayout.HORIZONTAL);
		intervalRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
		intervalRow.setPadding(0,10,0,10);
		TextView intervalLabel=new TextView(this);
		intervalLabel.setText("备份间隔: ");
		intervalLabel.setTextColor(0xFFCCCCCC);
		intervalRow.addView(intervalLabel);
		intervalSpinner=new Spinner(this);
		ArrayAdapter<String> spinAdp=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,
			new String[]{"手动","每30分钟","每1小时","每2小时","每6小时","每12小时","每天"});
		spinAdp.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
		intervalSpinner.setAdapter(spinAdp);
		String savedInterval=ConfigProvider.getString("BackupInterval","0");
		intervalSpinner.setSelection(Integer.parseInt(savedInterval));
		intervalRow.addView(intervalSpinner);
		layout.addView(intervalRow);

		// 勾选列表
		TextView listTitle=new TextView(this);
		listTitle.setText("选择要备份的文件/文件夹:");
		listTitle.setTextColor(0xFFFFFFFF);
		listTitle.setTextSize(14);
		listTitle.setPadding(0,10,0,10);
		layout.addView(listTitle);

		fileListLayout=new LinearLayout(this);
		fileListLayout.setOrientation(LinearLayout.VERTICAL);
		layout.addView(fileListLayout);

		// 按钮行
		LinearLayout btnRow=new LinearLayout(this);
		btnRow.setOrientation(LinearLayout.HORIZONTAL);
		btnRow.setPadding(0,15,0,15);

		Button backupNow=new Button(this);
		backupNow.setText("立即备份");
		backupNow.setOnClickListener(v->doBackup());
		btnRow.addView(backupNow);

		Button selectAll=new Button(this);
		selectAll.setText("全选");
		selectAll.setOnClickListener(v->{for(FileItem fi:fileItems)fi.checked=true;refreshFileList();});
		btnRow.addView(selectAll);

		Button unselectAll=new Button(this);
		unselectAll.setText("取消全选");
		unselectAll.setOnClickListener(v->{for(FileItem fi:fileItems)fi.checked=false;refreshFileList();});
		btnRow.addView(unselectAll);

		layout.addView(btnRow);

		statusText=new TextView(this);
		statusText.setTextColor(0xFFAAAAAA);
		statusText.setTextSize(13);
		layout.addView(statusText);

		scroll.addView(layout);
		setContentView(scroll);

		loadFileList();
		loadSchedule();
	}

	private void loadFileList()
	{
		fileItems.clear();
		File base=new File(basePath);
		if(!base.exists()){statusText.setText("目录不存在: "+basePath);return;}
		File[] files=base.listFiles();
		if(files!=null)
		{
			Arrays.sort(files);
			for(File f:files)
			{
				FileItem fi=new FileItem(f.getAbsolutePath(),f.isDirectory());
				fi.checked=isPathSelected(fi.path);
				fileItems.add(fi);
			}
		}
		refreshFileList();
	}

	private boolean isPathSelected(String path)
	{
		String saved=ConfigProvider.getString("BackupSelected","");
		if(saved.isEmpty())return false;
		for(String s:saved.split("\\|"))if(s.equals(path))return true;
		return false;
	}

	private void saveSelected()
	{
		StringBuilder sb=new StringBuilder();
		for(FileItem fi:fileItems)if(fi.checked)sb.append(fi.path).append("|");
		ConfigProvider.set("BackupSelected",sb.toString());
	}

	private void refreshFileList()
	{
		fileListLayout.removeAllViews();
		for(final FileItem fi:fileItems)
		{
			LinearLayout row=new LinearLayout(this);
			row.setOrientation(LinearLayout.HORIZONTAL);
			row.setGravity(android.view.Gravity.CENTER_VERTICAL);
			row.setPadding(10,8,10,8);
			row.setBackgroundColor(0xFF2D2D30);
			row.setLayoutParams(new LinearLayout.LayoutParams(-1,-2));
			((LinearLayout.LayoutParams)row.getLayoutParams()).setMargins(0,3,0,3);

			CheckBox cb=new CheckBox(this);
			cb.setChecked(fi.checked);
			cb.setOnCheckedChangeListener((b,y)->{fi.checked=y;saveSelected();});
			row.addView(cb);

			ImageView icon=new ImageView(this);
			icon.setImageResource(fi.isDir?R.drawable.ic_folder:R.drawable.ic_description);
			icon.setPadding(8,0,8,0);
			row.addView(icon);

			TextView tv=new TextView(this);
			tv.setText(fi.name());
			tv.setTextColor(0xFFCCCCCC);
			tv.setTextSize(14);
			row.addView(tv);
			fileListLayout.addView(row);
		}
	}

	private void showDestPicker()
	{
		final EditText input=new EditText(this);
		input.setText(destDir.getAbsolutePath());
		input.setHint("输入备份保存路径");
		new AlertDialog.Builder(this)
			.setTitle("备份目标路径")
			.setView(input)
			.setPositiveButton("确定",(d,w)->{
				String path=input.getText().toString().trim();
				if(path.isEmpty())return;
				destDir=new File(path);
				if(!destDir.exists())destDir.mkdirs();
				ConfigProvider.set("BackupDest",destDir.getAbsolutePath());
				destPathText.setText("保存到: "+destDir.getAbsolutePath());
			})
			.setNegativeButton("取消",null)
			.show();
	}

	private void doBackup()
	{
		List<FileItem> selected=new ArrayList<>();
		for(FileItem fi:fileItems)if(fi.checked)selected.add(fi);
		if(selected.isEmpty()){Toast.makeText(this,"请先选择要备份的文件",Toast.LENGTH_SHORT).show();return;}

		String time=new SimpleDateFormat("yyyyMMdd_HHmmss",Locale.getDefault()).format(new Date());
		final File zipFile=new File(destDir,"backup_"+time+".zip");
		statusText.setText("正在备份...");
		final int total=selected.size();

		new Thread(()->{
			try
			{
				ZipOutputStream zos=new ZipOutputStream(new FileOutputStream(zipFile));
				byte[] buf=new byte[8192];
				for(int i=0;i<selected.size();i++)
				{
					FileItem fi=selected.get(i);
					final int progress=i+1;
					runOnUiThread(()->statusText.setText("正在备份 ("+progress+"/"+total+"): "+fi.name()));
					addToZip(fi.path,basePath,zos,buf);
				}
				zos.close();
				runOnUiThread(()->{
					statusText.setText("备份完成: "+zipFile.getName());
					Toast.makeText(this,"备份成功: "+zipFile.getName(),Toast.LENGTH_SHORT).show();
				});
			}
			catch(Exception e)
			{
				runOnUiThread(()->statusText.setText("备份失败: "+e.getMessage()));
			}
		}).start();
	}

	private void addToZip(String path,String base,ZipOutputStream zos,byte[] buf) throws IOException
	{
		File file=new File(path);
		String entryName=file.getAbsolutePath().substring(base.length()+1);
		if(file.isDirectory())
		{
			File[] children=file.listFiles();
			if(children!=null)for(File c:children)addToZip(c.getAbsolutePath(),base,zos,buf);
		}
		else
		{
			ZipEntry ze=new ZipEntry(entryName);
			zos.putNextEntry(ze);
			FileInputStream fis=new FileInputStream(file);
			int len;
			while((len=fis.read(buf))>0)zos.write(buf,0,len);
			fis.close();
			zos.closeEntry();
		}
	}

	private void loadSchedule()
	{
		int idx=Integer.parseInt(ConfigProvider.getString("BackupInterval","0"));
		if(idx>0)
		{
			timerRunning=true;
			scheduleBackup(idx);
			statusText.setText(statusText.getText()+" | 定时备份已开启");
		}
	}

	private void scheduleBackup(int intervalIdx)
	{
		if(timerRunnable!=null)timerHandler.removeCallbacks(timerRunnable);
		long[] intervals={0,30*60000,60*60000,120*60000,360*60000,720*60000,1440*60000};
		final long ms=intervals[Math.min(intervalIdx,intervals.length-1)];
		if(ms==0)return;
		timerRunnable=new Runnable(){
			@Override
			public void run(){
				doBackup();
				timerHandler.postDelayed(this,ms);
			}
		};
		timerHandler.postDelayed(timerRunnable,ms);
	}

	@Override
	protected void onDestroy()
	{
		super.onDestroy();
		if(timerRunnable!=null)timerHandler.removeCallbacks(timerRunnable);
		String intervalIdx=String.valueOf(intervalSpinner.getSelectedItemPosition());
		ConfigProvider.set("BackupInterval",intervalIdx);
	}
}
