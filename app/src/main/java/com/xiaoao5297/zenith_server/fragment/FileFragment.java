package com.xiaoao5297.zenith_server.fragment;

import android.content.Intent;
import android.os.Bundle;
import android.os.Environment;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.fragment.app.Fragment;

import com.xiaoao5297.zenith_server.R;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import com.xiaoao5297.zenith_server.activity.MainActivity;
import com.xiaoao5297.zenith_server.utils.ConfigProvider;

public class FileFragment extends Fragment
{
	private File currentDir;
	private File baseDir;
	private ListView listView;
	private TextView pathView;
	private List<FileItem> fileList=new ArrayList<>();

	@Override
	public View onCreateView(LayoutInflater inflater,ViewGroup container,Bundle savedInstanceState)
	{
		android.widget.LinearLayout layout=new android.widget.LinearLayout(getActivity());
		layout.setOrientation(android.widget.LinearLayout.VERTICAL);
		layout.setBackgroundColor(0xFF1B1B1F);

		pathView=new TextView(getActivity());
		pathView.setTextColor(0xFFAAAAAA);
		pathView.setTextSize(14);
		pathView.setPadding(30,20,30,10);
		layout.addView(pathView);

		listView=new ListView(getActivity());
		listView.setBackgroundColor(0xFF1B1B1F);
		listView.setDivider(null);
		listView.setPadding(20,0,20,0);
		listView.setOnItemClickListener((parent,view,position,id)->{
			FileItem item=fileList.get(position);
			File clicked=new File(currentDir,item.name);
			if(clicked.isDirectory())
			{
				if("..".equals(item.name) && !currentDir.equals(baseDir))
					currentDir=currentDir.getParentFile();
				else if(!"..".equals(item.name))
					currentDir=clicked;
				else return;
				loadFiles();
			}
			else if(clicked.isFile()) openFile(clicked);
		});
		layout.addView(listView);

		String base=Environment.getExternalStorageDirectory().getAbsolutePath()
			+ (ConfigProvider.getBoolean("NukkitMode",false) ? "/Nukkit" : "/PocketMine");
		baseDir=new File(base);
		if(!baseDir.exists()) baseDir.mkdirs();
		currentDir=baseDir;
		return layout;
	}

	@Override
	public void onResume()
	{
		super.onResume();
		String newBase=Environment.getExternalStorageDirectory().getAbsolutePath()
			+ (ConfigProvider.getBoolean("NukkitMode",false) ? "/Nukkit" : "/PocketMine");
		File newBaseDir=new File(newBase);
		if(!newBaseDir.equals(baseDir))
		{
			baseDir=newBaseDir;
			if(!baseDir.exists()) baseDir.mkdirs();
			currentDir=baseDir;
		}
		loadFiles();
	}

	private int getIconRes(String name,boolean isDir)
	{
		if(isDir) return com.xiaoao5297.zenith_server.R.drawable.ic_folder;
		String ext=name.contains(".")?name.substring(name.lastIndexOf('.')+1).toLowerCase():"";
		if("php".equals(ext)) return com.xiaoao5297.zenith_server.R.drawable.ic_php;
		if("java".equals(ext)) return com.xiaoao5297.zenith_server.R.drawable.ic_android;
		if("json".equals(ext)||"xml".equals(ext)||"html".equals(ext)||"yml".equals(ext)||"yaml".equals(ext)||"js".equals(ext)||"py".equals(ext)||"c".equals(ext)||"h".equals(ext)||"cpp".equals(ext))
			return com.xiaoao5297.zenith_server.R.drawable.ic_code;
		if("zip".equals(ext)||"jar".equals(ext)||"phar".equals(ext)||"tar".equals(ext)||"gz".equals(ext))
			return com.xiaoao5297.zenith_server.R.drawable.ic_archive;
		if("png".equals(ext)||"jpg".equals(ext)||"jpeg".equals(ext)||"gif".equals(ext))
			return com.xiaoao5297.zenith_server.R.drawable.ic_storage;
		return com.xiaoao5297.zenith_server.R.drawable.ic_description;
	}

	private void loadFiles()
	{
		if(!currentDir.exists())
		{
			pathView.setText("目录不存在: "+currentDir.getAbsolutePath());
			listView.setAdapter(null);
			return;
		}
		pathView.setText("当前: "+currentDir.getAbsolutePath());
		fileList.clear();
		if(!currentDir.equals(baseDir)) fileList.add(new FileItem("..",true));
		File[] files=currentDir.listFiles();
		if(files!=null)
		{
			java.util.Arrays.sort(files);
			for(File f:files) fileList.add(new FileItem(f.getName(),f.isDirectory()));
		}
		listView.setAdapter(new ArrayAdapter<FileItem>(getActivity(),R.layout.file_list_item,R.id.file_name,fileList)
		{
			@Override
			public View getView(int pos,View v,ViewGroup parent)
			{
				View row=super.getView(pos,v,parent);
				FileItem item=getItem(pos);
				((ImageView)row.findViewById(R.id.file_icon)).setImageResource(getIconRes(item.name,item.isDir));
				((TextView)row.findViewById(R.id.file_name)).setText(item.name);
				return row;
			}
		});
	}

	private void openFile(File file)
	{
		try
		{
			Intent intent=new Intent(getActivity(),com.xiaoao5297.zenith_server.activity.EditorActivity.class);
			intent.putExtra("path",file.getAbsolutePath());
			startActivity(intent);
		}
		catch(Exception e)
		{
			Toast.makeText(getActivity(),"无法打开文件: "+e.getMessage(),Toast.LENGTH_SHORT).show();
		}
	}

	private static class FileItem
	{
		final String name;
		final boolean isDir;
		FileItem(String n,boolean d){name=n;isDir=d;}
		@Override public String toString(){return name;}
	}
}

