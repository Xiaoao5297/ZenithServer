package com.xiaoao5297.zenith_server.activity;

import android.content.Intent;
import android.os.Bundle;
import android.os.Environment;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import android.app.ProgressDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.xiaoao5297.zenith_server.R;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.xiaoao5297.zenith_server.utils.ConfigProvider;
import com.xiaoao5297.zenith_server.utils.ServerUtils;
import java.util.HashSet;
import java.util.Set;

public class FileBrowserActivity extends AppCompatActivity
{
	private static final long MAX_DIRECT_OPEN=5*1024*1024;
	private static final Set<String> TEXT_EXTENSIONS=new HashSet<>(Arrays.asList(
		"txt","yml","yaml","json","xml","html","php","py","java","js","c","h","cpp","css","md",
		"ini","cfg","conf","properties","sh","bat","env","gitignore","log","sql","rb","lua","go",
		"rs","ts","tsx","vue","svelte","kt","swift","pl","pm","tpl","twig","env"
	));
	private static final Set<String> CONFIG_EXTENSIONS=new HashSet<>(Arrays.asList(
		"yml","yaml","properties"
	));

	private static ClipboardItem clipboard=null;

	private File currentDir;
	private File baseDir;
	private ListView listView;
	private TextView pathView;
	private List<FileItem> fileList=new ArrayList<>();

	private static class ClipboardItem
	{
		final File file;
		final boolean isCut;
		ClipboardItem(File f,boolean c){file=f;isCut=c;}
	}

	private static class FileItem
	{
		final String name;
		final boolean isDir;
		final boolean isSpecial;
		FileItem(String n,boolean d){name=n;isDir=d;isSpecial=false;}
		FileItem(String n,boolean d,boolean s){name=n;isDir=d;isSpecial=s;}
	}

	@Override
	protected void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);
		setTitle(R.string.file_manager);

		LinearLayout layout=new LinearLayout(this);
		layout.setOrientation(LinearLayout.VERTICAL);
		layout.setBackgroundColor(0xFF1B1B1F);

		pathView=new TextView(this);
		pathView.setTextColor(0xFFAAAAAA);
		pathView.setTextSize(14);
		pathView.setPadding(30,20,30,10);
		layout.addView(pathView);

		listView=new ListView(this);
		listView.setBackgroundColor(0xFF1B1B1F);
		listView.setDivider(null);
		listView.setPadding(20,0,20,0);

		listView.setOnItemClickListener((parent,view,position,id)->{
			FileItem item=fileList.get(position);
			if(".".equals(item.name)) return;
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

		setContentView(layout);

		String base=Environment.getExternalStorageDirectory().getAbsolutePath()
			+ (ConfigProvider.getBoolean("NukkitMode",false) ? "/Nukkit" : "/PocketMine");
		baseDir=new File(base);
		if(!baseDir.exists()) baseDir.mkdirs();
		currentDir=baseDir;
		loadFiles();
	}

	private int getIconRes(String name,boolean isDir)
	{
		if(isDir) return R.drawable.ic_folder;
		String ext=name.contains(".")?name.substring(name.lastIndexOf('.')+1).toLowerCase():"";
		if("php".equals(ext)) return R.drawable.ic_php;
		if("java".equals(ext)) return R.drawable.ic_android;
		if("json".equals(ext)||"xml".equals(ext)||"html".equals(ext)||"yml".equals(ext)||"yaml".equals(ext)||"js".equals(ext)||"py".equals(ext)||"c".equals(ext)||"h".equals(ext)||"cpp".equals(ext))
			return R.drawable.ic_code;
		if("zip".equals(ext)||"jar".equals(ext)||"phar".equals(ext)||"tar".equals(ext)||"gz".equals(ext))
			return R.drawable.ic_archive;
		if("png".equals(ext)||"jpg".equals(ext)||"jpeg".equals(ext)||"gif".equals(ext))
			return R.drawable.ic_storage;
		return R.drawable.ic_description;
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
		fileList.add(new FileItem(".",true,true));
		if(!currentDir.equals(baseDir)) fileList.add(new FileItem("..",true,true));
		File[] files=currentDir.listFiles();
		if(files!=null)
		{
			Arrays.sort(files);
			for(File f:files) fileList.add(new FileItem(f.getName(),f.isDirectory()));
		}
		listView.setAdapter(new ArrayAdapter<FileItem>(this,R.layout.file_list_item,R.id.file_name,fileList)
		{
			@Override
			public View getView(int pos,View v,ViewGroup parent)
			{
				View row=super.getView(pos,v,parent);
				FileItem item=getItem(pos);
				ImageView icon=row.findViewById(R.id.file_icon);
				TextView name=row.findViewById(R.id.file_name);
				ImageView more=row.findViewById(R.id.file_more);
				if(".".equals(item.name))
				{
					icon.setImageResource(R.drawable.ic_folder);
					more.setVisibility(View.GONE);
					row.setOnClickListener(v2->{
						if(clipboard!=null) pasteFile();
					});
					if(clipboard!=null)
					{
						name.setText(". (点击粘贴)");
						name.setTextColor(0xFFFFCC00);
					}
					else
					{
						name.setText(". (当前目录)");
						name.setTextColor(0xFFAAAAAA);
					}
				}
				else if("..".equals(item.name))
				{
					icon.setImageResource(R.drawable.ic_folder);
					name.setText("..");
					name.setTextColor(0xFFAAAAAA);
					more.setVisibility(View.GONE);
					row.setOnClickListener(null);
				}
				else
				{
					icon.setImageResource(getIconRes(item.name,item.isDir));
					name.setText(item.name);
					name.setTextColor(0xFFCCCCCC);
					more.setVisibility(View.VISIBLE);
					row.setOnClickListener(null);
					final File file=new File(currentDir,item.name);
					more.setOnClickListener(v2->showFileMenu(file,item));
				}
				return row;
			}
		});
	}

	private void showFileMenu(final File file,final FileItem item)
	{
		new AlertDialog.Builder(this)
			.setTitle(item.name)
			.setItems(new String[]{"删除","重命名","复制","剪切"},(d,w)->{
				switch(w)
				{
				case 0: deleteFile(file,item); break;
				case 1: renameFile(file,item); break;
				case 2: copyFile(file); break;
				case 3: cutFile(file); break;
				}
			})
			.setNegativeButton("取消",null)
			.show();
	}

	private void deleteFile(final File file,final FileItem item)
	{
		new AlertDialog.Builder(this)
			.setTitle("确认删除")
			.setMessage("确定要删除「"+item.name+"」吗？"+(item.isDir?"\n目录内所有文件也会被删除。":""))
			.setPositiveButton("删除",(d,w)->{
				final ProgressDialog pd=ProgressDialog.show(this,"","正在删除...",true,false);
				new Thread(()->{
					try
					{
						if(item.isDir) deleteRecursive(file);
						else file.delete();
						runOnUiThread(()->{
							pd.dismiss();
							Toast.makeText(FileBrowserActivity.this,"已删除",Toast.LENGTH_SHORT).show();
							loadFiles();
						});
					}
					catch(final Exception e)
					{
						runOnUiThread(()->{
							pd.dismiss();
							Toast.makeText(FileBrowserActivity.this,"删除失败: "+e.getMessage(),Toast.LENGTH_SHORT).show();
						});
					}
				}).start();
			})
			.setNegativeButton("取消",null)
			.show();
	}

	private void deleteRecursive(File dir)
	{
		File[] children=dir.listFiles();
		if(children!=null) for(File c:children)
		{
			if(c.isDirectory()) deleteRecursive(c);
			c.delete();
		}
		dir.delete();
	}

	private void renameFile(final File file,final FileItem item)
	{
		final EditText input=new EditText(this);
		input.setText(item.name);
		new AlertDialog.Builder(this)
			.setTitle("重命名")
			.setView(input)
			.setPositiveButton("确定",(d,w)->{
				String newName=input.getText().toString().trim();
				if(newName.isEmpty()) return;
				File dest=new File(file.getParent(),newName);
				if(dest.exists())
				{
					Toast.makeText(this,"目标文件已存在",Toast.LENGTH_SHORT).show();
					return;
				}
				if(file.renameTo(dest))
				{
					Toast.makeText(this,"重命名成功",Toast.LENGTH_SHORT).show();
					loadFiles();
				}
				else
				{
					Toast.makeText(this,"重命名失败",Toast.LENGTH_SHORT).show();
				}
			})
			.setNegativeButton("取消",null)
			.show();
	}

	private void copyFile(File file)
	{
		clipboard=new ClipboardItem(file,false);
		Toast.makeText(this,"已复制: "+file.getName(),Toast.LENGTH_SHORT).show();
		loadFiles();
	}

	private void cutFile(File file)
	{
		clipboard=new ClipboardItem(file,true);
		Toast.makeText(this,"已剪切: "+file.getName(),Toast.LENGTH_SHORT).show();
		loadFiles();
	}

	private void pasteFile()
	{
		if(clipboard==null) return;
		final File src=clipboard.file;
		if(src.getAbsolutePath().startsWith(currentDir.getAbsolutePath()+"/") || src.getAbsolutePath().equals(currentDir.getAbsolutePath()))
		{
			Toast.makeText(this,"不能将文件/文件夹粘贴到自身内部",Toast.LENGTH_SHORT).show();
			return;
		}
		final File dest=new File(currentDir,src.getName());
		if(dest.exists())
		{
			Toast.makeText(this,"目标已存在同名的文件或文件夹",Toast.LENGTH_SHORT).show();
			return;
		}
		new Thread(()->{
			try
			{
				if(clipboard.isCut) src.renameTo(dest);
				else copyRecursive(src,dest);
				runOnUiThread(()->{
					clipboard=null;
					Toast.makeText(FileBrowserActivity.this,"粘贴完成",Toast.LENGTH_SHORT).show();
					loadFiles();
				});
			}
			catch(final Exception e)
			{
				runOnUiThread(()->Toast.makeText(FileBrowserActivity.this,"粘贴失败: "+e.getMessage(),Toast.LENGTH_SHORT).show());
			}
		}).start();
	}

	private void copyRecursive(File src,File dest) throws IOException
	{
		if(src.isDirectory())
		{
			dest.mkdirs();
			File[] children=src.listFiles();
			if(children!=null) for(File c:children)
			{
				copyRecursive(c,new File(dest,c.getName()));
			}
		}
		else
		{
			ServerUtils.copyStream(new FileInputStream(src),new FileOutputStream(dest));
		}
	}

	private void openFile(File file)
	{
		String ext=file.getName().contains(".")?file.getName().substring(file.getName().lastIndexOf('.')+1).toLowerCase():"";
		boolean knownText=TEXT_EXTENSIONS.contains(ext);
		long size=file.length();
		if(knownText && size<=MAX_DIRECT_OPEN)
		{
			launchEditor(file);
			return;
		}
		StringBuilder msg=new StringBuilder();
		if(size>MAX_DIRECT_OPEN)
		{
			msg.append("文件大小 ").append(size/1024/1024).append("MB，超过 5MB，");
		}
		if(!knownText)
		{
			if(msg.length()>0) msg.append("且");
			msg.append("文件格式 (").append(ext).append(") 不是文本格式");
		}
		msg.append("，确定要以文本编辑器打开吗？");
		new AlertDialog.Builder(this)
			.setTitle("打开确认")
			.setMessage(msg.toString())
			.setPositiveButton("确定",(d,w)->launchEditor(file))
			.setNegativeButton("取消",null)
			.show();
	}

	private void launchEditor(File file)
	{
		try
		{
			String ext=file.getName().contains(".")?file.getName().substring(file.getName().lastIndexOf('.')+1).toLowerCase():"";
			Class<?> cls=CONFIG_EXTENSIONS.contains(ext)?ConfigEditorActivity.class:EditorActivity.class;
			Intent intent=new Intent(this,cls);
			intent.putExtra("path",file.getAbsolutePath());
			startActivity(intent);
		}
		catch(Exception e)
		{
			Toast.makeText(this,"无法打开文件: "+e.getMessage(),Toast.LENGTH_SHORT).show();
		}
	}

	@Override
	public void onBackPressed()
	{
		if(!currentDir.equals(baseDir))
		{
			currentDir=currentDir.getParentFile();
			loadFiles();
		}
		else
		{
			super.onBackPressed();
		}
	}
}
